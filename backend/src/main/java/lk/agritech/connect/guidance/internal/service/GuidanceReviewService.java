package lk.agritech.connect.guidance.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.OfficerAdvice;
import lk.agritech.connect.guidance.internal.repository.AdminArticleRow;
import lk.agritech.connect.guidance.internal.repository.GuidanceDistrictQueries;
import lk.agritech.connect.guidance.internal.repository.GuidanceReviewQueries;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceSummary;
import lk.agritech.connect.guidance.internal.web.dto.CorrectGuidanceArticleRequest;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceCrop;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFormOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.SaveGuidanceArticleRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Review and publish guidance (ATC-042), so only approved advice is public.
 * <p>
 * An administrator writes a draft and sends it for review. A reviewer (an administrator
 * in Release 1, who may also be the writer) corrects it if needed, then publishes it or
 * sends it back to draft with a reason. Nothing is shown to farmers until it is
 * published. A published article can be corrected, with a reason, or archived; it keeps
 * its first publish date and source, and farmers see when it was updated (ATC-040).
 * <p>
 * The source is needed before an article goes to review, so only sourced advice is ever
 * shown as official guidance (ATC-040; the database checks this again on publish).
 * Publishing, sending back, correcting and archiving are recorded in the audit history.
 */
@Service
public class GuidanceReviewService {

	private static final String ARTICLE = "Guidance article";

	private static final Set<ArticleStatus> EDITABLE = Set.of(ArticleStatus.DRAFT, ArticleStatus.IN_REVIEW);

	private final GuidanceReviewQueries queries;

	private final GuidanceDistrictQueries districts;

	private final GuidanceAuditTrail audit;

	public GuidanceReviewService(GuidanceReviewQueries queries, GuidanceDistrictQueries districts,
			GuidanceAuditTrail audit) {
		this.queries = queries;
		this.districts = districts;
		this.audit = audit;
	}

	/** One page of articles in one status, or in all of them, newest change first. */
	@Transactional(readOnly = true)
	public AdminGuidanceListResponse list(ArticleStatus status, int page, int size) {
		long totalItems = this.queries.count(status);
		List<AdminGuidanceSummary> items = (totalItems == 0) ? List.of()
				: this.queries.findPage(status, size, (long) page * size)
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
		long id = this.queries.insertDraft(content, request.language(), authorId);
		this.districts.replace(id, content.districtIds());
		return get(id);
	}

	/**
	 * Changes a draft, or corrects an article in review before it is published. A
	 * published article is corrected with {@link #correct}, with a reason.
	 */
	@Transactional
	public AdminGuidanceArticleResponse update(long id, SaveGuidanceArticleRequest request) {
		AdminArticleRow article = lock(id);
		if (!EDITABLE.contains(article.status())) {
			throw new ConflictException((article.status() == ArticleStatus.PUBLISHED)
					? "This article is published. Correct it instead, and say why."
					: "This article is archived and can no longer be changed.");
		}
		ArticleContent content = request.content();
		checkTags(content, article.content().cropId());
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
		return toResponse(saved);
	}

	/**
	 * Publishes an article in review, so farmers can see it. The reviewer and the time
	 * are kept; the publish date is the first one.
	 */
	@Transactional
	public AdminGuidanceArticleResponse publish(long id, long reviewerId) {
		AdminArticleRow article = lock(id);
		require(article, ArticleStatus.IN_REVIEW,
				"Only an article in review can be published. Send it for review " + "first.");
		requireSource(article, "Add the source before publishing this article.");
		this.queries.publish(id, reviewerId);
		AdminArticleRow saved = find(id);
		this.audit.published(saved, reviewerId);
		return toResponse(saved);
	}

	/**
	 * Corrects a published article. It stays published with its first publish date;
	 * farmers see when it was updated. The one who corrects it becomes its reviewer.
	 */
	@Transactional
	public AdminGuidanceArticleResponse correct(long id, CorrectGuidanceArticleRequest request, long reviewerId) {
		AdminArticleRow article = lock(id);
		require(article, ArticleStatus.PUBLISHED,
				"Only a published article can be corrected. Change the draft " + "instead.");
		ArticleContent content = request.content();
		if (content.equals(article.content())) {
			throw new ConflictException("Nothing was changed. Change the text, tags or source first.");
		}
		checkTags(content, article.content().cropId());
		this.queries.correct(id, content, reviewerId);
		this.districts.replace(id, content.districtIds());
		AdminArticleRow saved = find(id);
		this.audit.corrected(article.content(), saved, reviewerId, ArticleContent.clean(request.reason()));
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

	private static AdminGuidanceArticleResponse toResponse(AdminArticleRow row) {
		ArticleContent content = row.content();
		return new AdminGuidanceArticleResponse(row.id(), row.translationGroupId(), row.status(), content.articleType(),
				crop(row), content.cropStage(), content.topic(), row.language(), content.title(), content.body(),
				content.sourceName(), content.sourceUrl(), content.sourcePublishedOn(), content.districtIds(),
				row.authorId(), row.reviewNote(), row.reviewedBy(), row.reviewedAt(), row.publishedAt(),
				row.createdAt(), row.updatedAt(), content.officerAdvised());
	}

}
