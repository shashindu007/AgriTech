package lk.agritech.connect.guidance.internal.domain;

/**
 * Where an article is in review and publishing (ATC-042). Same values as the
 * {@code guidance_articles.status} check in the database.
 * <p>
 * {@code DRAFT -> IN_REVIEW -> PUBLISHED -> ARCHIVED}. A reviewer can send an article in
 * review back to {@code DRAFT}. Only {@code PUBLISHED} articles are shown to farmers.
 */
public enum ArticleStatus {

	/** Being written. Can be changed freely. */
	DRAFT,

	/** Waiting for a reviewer, who can still correct it before publishing. */
	IN_REVIEW,

	/** Shown to farmers. A change is a correction, with a reason. */
	PUBLISHED,

	/** Taken down. No longer shown to farmers. */
	ARCHIVED

}
