package lk.agritech.connect.guidance.internal.service;

import java.util.List;

import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.repository.AdminArticleRow;
import lk.agritech.connect.guidance.internal.repository.GuidanceReviewQueries;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFormOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.MyGuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.SaveGuidanceArticleRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Local advice of agricultural officers (ATC-041). An officer writes a draft and sends it
 * for review; only an administrator publishes it ({@link GuidanceReviewService}).
 * <p>
 * This class only says what an officer may touch: their own articles, and only while they
 * are drafts, so the text never changes while an administrator checks it. The rules of an
 * article itself are the same for everyone and stay in {@link GuidanceReviewService}.
 */
@Service
public class OfficerGuidanceService {

	private final GuidanceReviewService articles;

	private final GuidanceReviewQueries queries;

	public OfficerGuidanceService(GuidanceReviewService articles, GuidanceReviewQueries queries) {
		this.articles = articles;
		this.queries = queries;
	}

	/** What this officer wrote, in one status or in all of them, newest change first. */
	@Transactional(readOnly = true)
	public AdminGuidanceListResponse list(ArticleStatus status, long officerId, int page, int size) {
		return this.articles.list(status, officerId, page, size);
	}

	/** The choices of the article form, the same as for administrators. */
	@Transactional(readOnly = true)
	public GuidanceFormOptionsResponse formOptions() {
		return this.articles.formOptions();
	}

	/** One article of this officer, in any status. */
	@Transactional(readOnly = true)
	public MyGuidanceArticleResponse get(long id, long officerId) {
		this.queries.find(id).filter((article) -> isWrittenBy(article, officerId)).orElseThrow(this::notFound);
		return MyGuidanceArticleResponse.of(this.articles.get(id));
	}

	/** Saves a new draft. */
	@Transactional
	public MyGuidanceArticleResponse create(SaveGuidanceArticleRequest request, long officerId) {
		return MyGuidanceArticleResponse.of(this.articles.create(request, officerId));
	}

	/** Changes a draft of this officer. */
	@Transactional
	public MyGuidanceArticleResponse update(long id, SaveGuidanceArticleRequest request, long officerId) {
		List<AdminArticleRow> versions = this.queries.findVersionsForUpdate(id);
		AdminArticleRow draft = requireOwnDraft(versions, id, officerId);
		requireOtherVersionsUntouched(versions, draft, request);
		return MyGuidanceArticleResponse.of(this.articles.update(id, request));
	}

	/** Sends a draft of this officer for review. */
	@Transactional
	public MyGuidanceArticleResponse submit(long id, long officerId) {
		requireOwnDraft(this.queries.findVersionsForUpdate(id), id, officerId);
		return MyGuidanceArticleResponse.of(this.articles.submit(id));
	}

	/**
	 * The draft this officer may change. The versions are locked until the change is
	 * saved, so an administrator cannot decide about it in between.
	 */
	private AdminArticleRow requireOwnDraft(List<AdminArticleRow> versions, long id, long officerId) {
		AdminArticleRow article = versions.stream()
			.filter((version) -> version.id() == id && isWrittenBy(version, officerId))
			.findFirst()
			.orElseThrow(this::notFound);
		if (article.status() != ArticleStatus.DRAFT) {
			throw new ConflictException("This advice was sent for review, so it cannot be changed now.");
		}
		return article;
	}

	/**
	 * All languages of an article share their tags (ATC-046), and the other languages are
	 * written by administrators. So an officer cannot change what is shared any more.
	 */
	private static void requireOtherVersionsUntouched(List<AdminArticleRow> versions, AdminArticleRow draft,
			SaveGuidanceArticleRequest request) {
		List<AdminArticleRow> others = versions.stream()
			.filter((version) -> version.id() != draft.id() && version.status() != ArticleStatus.ARCHIVED)
			.toList();
		boolean languageTaken = others.stream().anyMatch((version) -> version.language() == request.language());
		if (languageTaken || (!others.isEmpty() && !request.content().hasSameTags(draft.content()))) {
			throw new ConflictException("This advice also exists in another language. Ask an administrator to change "
					+ "its tags or language. You can still change the text.");
		}
	}

	private static boolean isWrittenBy(AdminArticleRow article, long officerId) {
		return article.authorId() != null && article.authorId() == officerId;
	}

	/** Also for an article of somebody else: nobody hears that it exists. */
	private NotFoundException notFound() {
		return new NotFoundException("Guidance article");
	}

}
