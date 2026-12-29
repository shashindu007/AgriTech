package lk.agritech.connect.guidance.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.OfficerAdvice;
import lk.agritech.connect.guidance.internal.domain.SafetyWording;
import lk.agritech.connect.guidance.internal.repository.AdminArticleRow;
import lk.agritech.connect.guidance.internal.repository.GuidanceDistrictQueries;
import lk.agritech.connect.guidance.internal.repository.GuidanceReviewQueries;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceSummary;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceVersion;
import lk.agritech.connect.guidance.internal.web.dto.CorrectGuidanceArticleRequest;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceCrop;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFormOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.SaveGuidanceArticleRequest;
import lk.agritech.connect.guidance.internal.web.dto.TranslateGuidanceArticleRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Review and publish guidance (ATC-042), so only approved advice is public.
 * <p>
 * An administrator writes a draft and sends it for review, or an agricultural officer
 * ({@link OfficerGuidanceService}, ATC-041). A reviewer (an administrator, who may also
 * be the writer) corrects it if needed, then publishes it or sends it back to draft with
 * a reason. Nothing is shown to farmers until it is published. A published article can be
 * corrected, with a reason, or archived; it keeps its first publish date and source, and
 * farmers see when it was updated (ATC-040).
 * <p>
 * The source is needed before an article goes to review, so only sourced advice is ever
 * shown as official guidance (ATC-040; the database checks this again on publish).
 * Publishing, sending back, correcting and archiving are recorded in the audit history.
 * <p>
 * An article can have one version in each language (ATC-046). Each version has its own
 * text, source and status, but they share their tags, so a filter finds all of them or
 * none. A draft never changes what is published: only a correction does.
 */
@Service
public class GuidanceReviewService {

	private static final String ARTICLE = "Guidance article";

	private static final Set<ArticleStatus> EDITABLE = Set.of(ArticleStatus.DRAFT, ArticleStatus.IN_REVIEW);

	private final GuidanceReviewQueries queries;

	private final GuidanceDistrictQueries districts;

	private final GuidanceAuditTrail audit;

	private final GuidanceNotifier notifier;

	private final AccountsApi accounts;

	public GuidanceReviewService(GuidanceReviewQueries queries, GuidanceDistrictQueries districts,
			GuidanceAuditTrail audit, GuidanceNotifier notifier, AccountsApi accounts) {
		this.queries = queries;
		this.districts = districts;
		this.audit = audit;
		this.notifier = notifier;
		this.accounts = accounts;
	}

	/**
	 * One page of articles in one status, or in all of them, newest change first.
	 * @param authorId only what this user wrote, or null for every writer
	 */
	@Transactional(readOnly = true)
	public AdminGuidanceListResponse list(ArticleStatus status, Long authorId, int page, int size) {
		long totalItems = this.queries.count(status, authorId);
		List<AdminGuidanceSummary> items = (totalItems == 0) ? List.of()
				: this.queries.findPage(status, authorId, size, (long) page * size)
					.stream()
					.map(GuidanceReviewService::toSummary)
					.toList();
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new AdminGuidanceListResponse(items, page, size, totalItems, totalPages);
	}

	/** One article in any status, with its text. */
	@Transactional(readOnly = true)
	public AdminGuidanceArticleResponse get(long id) {
		return toResponse(this.queries.find(id).orElseThrow(() -> new NotFoundException(ARTICLE)));
	}

	/**
	 * Every active crop, every district, and the topics that always show contact-officer
	 * advice, for the article form.
	 */
	@Transactional(readOnly = true)
	public GuidanceFormOptionsResponse formOptions() {
		return new GuidanceFormOptionsResponse(this.queries.findCrops()
			.stream()
			.map((crop) -> new GuidanceCrop(crop.id(), crop.nameEn(), crop.nameSi(), crop.nameTa()))
			.toList(), GuidanceService.toDistricts(this.districts.findAll()), OfficerAdvice.HIGH_RISK_TOPICS);
	}

	/** Saves a new draft. The writer is its author. */
	@Transactional
	public AdminGuidanceArticleResponse create(SaveGuidanceArticleRequest request, long authorId) {
		ArticleContent content = request.content();
		checkTags(content, null);
		long id = this.queries.insertDraft(content, request.language(), UUID.randomUUID(), authorId);
		this.districts.replace(id, content.districtIds());
		return get(id);
	}

	/**
	 * Adds the article in another language, as a draft with the same tags and source. The
	 * crop is not checked again: it is the same article, so it keeps a deactivated one.
	 */
	@Transactional
	public AdminGuidanceArticleResponse translate(long id, TranslateGuidanceArticleRequest request, long authorId) {
		List<AdminArticleRow> versions = lockVersions(id);
		AdminArticleRow article = version(versions, id);
		if (article.status() == ArticleStatus.ARCHIVED) {
			throw new ConflictException("This article is archived, so it cannot be translated.");
		}
		requireFreeLanguage(versions, request.language());
		ArticleContent content = article.content()
			.withWording(ArticleContent.clean(request.title()), ArticleContent.clean(request.body()));
		long translation = this.queries.insertDraft(content, request.language(), article.translationGroupId(),
				authorId);
		this.districts.replace(translation, content.districtIds());
		return get(translation);
	}

	/**
	 * Changes a draft, or corrects an article in review before it is published. A
	 * published article is corrected with {@link #correct}, with a reason. Changed tags
	 * change on the other versions too, unless one of them is published.
	 */
	@Transactional
	public AdminGuidanceArticleResponse update(long id, SaveGuidanceArticleRequest request) {
		List<AdminArticleRow> versions = lockVersions(id);
		AdminArticleRow article = version(versions, id);
		if (!EDITABLE.contains(article.status())) {
			throw new ConflictException((article.status() == ArticleStatus.PUBLISHED)
					? "This article is published. Correct it instead, and say why."
					: "This article is archived and can no longer be changed.");
		}
		List<AdminArticleRow> others = otherVersions(versions, id);
		requireFreeLanguage(others, request.language());
		ArticleContent content = request.content();
		checkTags(content, article.content().cropId());
		if (!content.hasSameTags(article.content())) {
			if (others.stream().anyMatch((other) -> other.status() == ArticleStatus.PUBLISHED)) {
				throw new ConflictException("This article is published in another language, and both share their tags. "
						+ "Correct the published version instead.");
			}
			others.forEach((other) -> saveTags(other, content));
		}
		this.queries.updateContent(id, content, request.language());
		this.districts.replace(id, content.districtIds());
		return get(id);
	}

	/** Sends a draft for review. It needs its source first. */
	@Transactional
	public AdminGuidanceArticleResponse submit(long id) {
		AdminArticleRow article = lock(id);
		require(article, ArticleStatus.DRAFT, "Only a draft can be sent for review.");
		requireSource(article, "Add the source before sending this article for review.");
		this.queries.submit(id);
		return get(id);
	}

	/** Sends an article in review back to draft, with what to fix. */
	@Transactional
	public AdminGuidanceArticleResponse sendBack(long id, String reason, long reviewerId) {
		AdminArticleRow article = lock(id);
		require(article, ArticleStatus.IN_REVIEW, "Only an article in review can be sent back.");
		this.queries.sendBack(id, reason);
		AdminArticleRow saved = find(id);
		this.audit.sentBack(saved, reviewerId, reason);
		this.notifier.sentBack(saved);
		return toResponse(saved);
	}

	/**
	 * Publishes an article in review, so farmers can see it. The reviewer and the time
	 * are kept; the publish date is the first one.
	 * @param safetyChecked whether the reviewer confirmed that a fluent Sinhala speaker
	 * checked the safety wording (ATC-046)
	 */
	@Transactional
	public AdminGuidanceArticleResponse publish(long id, boolean safetyChecked, long reviewerId) {
		AdminArticleRow article = lock(id);
		require(article, ArticleStatus.IN_REVIEW,
				"Only an article in review can be published. Send it for review " + "first.");
		requireSource(article, "Add the source before publishing this article.");
		if (SafetyWording.isCheckNeeded(article.language(), article.content())) {
			requireSafetyCheck(safetyChecked);
			this.queries.saveSafetyCheck(id, reviewerId);
		}
		this.queries.publish(id, reviewerId);
		AdminArticleRow saved = find(id);
		this.audit.published(saved, reviewerId);
		this.notifier.published(saved);
		return toResponse(saved);
	}

	/**
	 * Corrects a published article. It stays published with its first publish date;
	 * farmers see when it was updated. The one who corrects it becomes its reviewer.
	 * Changed tags change on the other versions too, and each published one is recorded.
	 */
	@Transactional
	public AdminGuidanceArticleResponse correct(long id, CorrectGuidanceArticleRequest request, long reviewerId) {
		List<AdminArticleRow> versions = lockVersions(id);
		AdminArticleRow article = version(versions, id);
		require(article, ArticleStatus.PUBLISHED,
				"Only a published article can be corrected. Change the draft " + "instead.");
		ArticleContent content = request.content();
		if (content.equals(article.content())) {
			throw new ConflictException("Nothing was changed. Change the text, tags or source first.");
		}
		checkTags(content, article.content().cropId());
		List<AdminArticleRow> retagged = otherVersions(versions, id).stream()
			.filter((other) -> !other.content().hasSameTags(content))
			.toList();
		boolean sameWording = content.hasSameWording(article.content());
		// Also another version that becomes a safety article with the new tags
		List<Long> toCheck = new ArrayList<>();
		if (checkMissing(article, content, sameWording)) {
			toCheck.add(id);
		}
		retagged.stream()
			.filter((other) -> other.status() == ArticleStatus.PUBLISHED && checkMissing(other, content, true))
			.forEach((other) -> toCheck.add(other.id()));
		if (!toCheck.isEmpty()) {
			requireSafetyCheck(Boolean.TRUE.equals(request.safetyWordingChecked()));
		}

		this.queries.correct(id, content, reviewerId);
		this.districts.replace(id, content.districtIds());
		retagged.forEach((other) -> saveTags(other, content));
		if (!sameWording) {
			// An earlier check was about the old words
			this.queries.saveSafetyCheck(id, null);
		}
		toCheck.forEach((checkedId) -> this.queries.saveSafetyCheck(checkedId, reviewerId));

		String reason = ArticleContent.clean(request.reason());
		AdminArticleRow saved = find(id);
		this.audit.corrected(article.content(), saved, reviewerId, reason);
		retagged.stream()
			.filter((other) -> other.status() == ArticleStatus.PUBLISHED)
			.forEach((other) -> this.audit.corrected(other.content(), find(other.id()), reviewerId, reason));
		return toResponse(saved);
	}

	/** Takes a published article down, so farmers no longer see it. */
	@Transactional
	public AdminGuidanceArticleResponse archive(long id, String reason, long reviewerId) {
		AdminArticleRow article = lock(id);
		require(article, ArticleStatus.PUBLISHED, "Only a published article can be archived.");
		this.queries.archive(id);
		AdminArticleRow saved = find(id);
		this.audit.archived(saved, reviewerId, reason);
		return toResponse(saved);
	}

	private AdminArticleRow lock(long id) {
		return this.queries.findForUpdate(id).orElseThrow(() -> new NotFoundException(ARTICLE));
	}

	private List<AdminArticleRow> lockVersions(long id) {
		return this.queries.findVersionsForUpdate(id);
	}

	private static AdminArticleRow version(List<AdminArticleRow> versions, long id) {
		return versions.stream()
			.filter((version) -> version.id() == id)
			.findFirst()
			.orElseThrow(() -> new NotFoundException(ARTICLE));
	}

	/** The other versions that can still change; archived ones stay as they were. */
	private static List<AdminArticleRow> otherVersions(List<AdminArticleRow> versions, long id) {
		return versions.stream()
			.filter((version) -> version.id() != id && version.status() != ArticleStatus.ARCHIVED)
			.toList();
	}

	private static void requireFreeLanguage(List<AdminArticleRow> versions, GuidanceLanguage language) {
		if (versions.stream()
			.anyMatch((version) -> version.language() == language && version.status() != ArticleStatus.ARCHIVED)) {
			throw new ConflictException(
					"This article already has a version in this language. Change that one instead.");
		}
	}

	/** Gives another version the tags of this content. Its text and source stay. */
	private void saveTags(AdminArticleRow version, ArticleContent tags) {
		this.queries.updateContent(version.id(), version.content().withTagsOf(tags), version.language());
		this.districts.replace(version.id(), tags.districtIds());
	}

	/** Whether the words farmers will read need a check that nobody confirmed yet. */
	private static boolean checkMissing(AdminArticleRow version, ArticleContent content, boolean sameWording) {
		return SafetyWording.isCheckNeeded(version.language(), content)
				&& (!sameWording || version.safetyCheckedAt() == null);
	}

	private static void requireSafetyCheck(boolean checked) {
		if (!checked) {
			throw new InvalidInputException(List.of(new InvalidField("safetyWordingChecked",
					"Ask a fluent Sinhala speaker to check the safety wording, then confirm it here.")));
		}
	}

	private AdminArticleRow find(long id) {
		return this.queries.find(id).orElseThrow(() -> new NotFoundException(ARTICLE));
	}

	private static void require(AdminArticleRow article, ArticleStatus status, String message) {
		if (article.status() != status) {
			throw new ConflictException(message);
		}
	}

	private static void requireSource(AdminArticleRow article, String message) {
		if (article.content().sourceName() == null) {
			throw new ConflictException(message);
		}
	}

	/**
	 * The crop and districts must be in their lists. Checked here, as the database would
	 * refuse them with a less helpful error. A deactivated crop (ATC-098) cannot be
	 * chosen, but an article that already has it keeps it.
	 * @param savedCropId the crop the article has now, or null
	 */
	private void checkTags(ArticleContent content, Integer savedCropId) {
		Integer cropId = content.cropId();
		List<InvalidField> invalid = new ArrayList<>();
		if (cropId != null && !cropId.equals(savedCropId) && !this.queries.isActiveCrop(cropId)) {
			invalid.add(new InvalidField("cropId", "Choose a crop from the list."));
		}
		if (!this.districts.allExist(content.districtIds())) {
			invalid.add(new InvalidField("districtIds", "Choose districts from the list."));
		}
		if (!invalid.isEmpty()) {
			throw new InvalidInputException(invalid);
		}
	}

	private static GuidanceCrop crop(AdminArticleRow row) {
		Integer cropId = row.content().cropId();
		return (cropId != null) ? new GuidanceCrop(cropId, row.cropNameEn(), row.cropNameSi(), row.cropNameTa()) : null;
	}

	private static AdminGuidanceSummary toSummary(AdminArticleRow row) {
		ArticleContent content = row.content();
		return new AdminGuidanceSummary(row.id(), row.status(), content.articleType(), crop(row), content.cropStage(),
				content.topic(), row.language(), content.title(), content.sourceName(), row.reviewNote(),
				row.publishedAt(), row.updatedAt());
	}

	private AdminGuidanceArticleResponse toResponse(AdminArticleRow row) {
		ArticleContent content = row.content();
		return new AdminGuidanceArticleResponse(row.id(), row.translationGroupId(), row.status(), content.articleType(),
				crop(row), content.cropStage(), content.topic(), row.language(), content.title(), content.body(),
				content.sourceName(), content.sourceUrl(), content.sourcePublishedOn(), content.districtIds(),
				row.authorId(), authorName(row.authorId()), row.reviewNote(), row.reviewedBy(), row.reviewedAt(),
				row.publishedAt(), row.createdAt(), row.updatedAt(), content.officerAdvised(),
				versions(row.translationGroupId()), SafetyWording.isCheckNeeded(row.language(), content),
				row.safetyCheckedBy(), row.safetyCheckedAt());
	}

	private String authorName(Long authorId) {
		return (authorId != null) ? this.accounts.findNames(List.of(authorId)).get(authorId) : null;
	}

	private List<AdminGuidanceVersion> versions(UUID group) {
		return this.queries.findVersions(group)
			.stream()
			.map((version) -> new AdminGuidanceVersion(version.id(), version.language(), version.status()))
			.toList();
	}

}
