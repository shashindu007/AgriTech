package lk.agritech.connect.guidance.internal.repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import lk.agritech.connect.guidance.internal.domain.ArticleContent;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Writes and reviews guidance articles (ATC-042) with plain SQL. Unlike
 * {@link GuidanceQueries}, it sees every status, so only administrators use it, and
 * officers for what they wrote themselves (ATC-041).
 * <p>
 * The service locks the row ({@link #findForUpdate}) and checks its status before every
 * change, so two reviewers never publish or change the same article at once. The time
 * comes from the database ({@code now()}, one value per transaction): publishing sets
 * {@code published_at} and {@code updated_at} to the same time, so a new article is never
 * shown as "Updated" (ATC-040). A correction keeps {@code published_at}.
 * <p>
 * Values from the user are always parameters, never part of the SQL text (SQL injection).
 */
@Repository
public class GuidanceReviewQueries {

	/*
	 * The SELECT in two parts, with the body column between them: the text for one
	 * article, null in lists. Joined with + so every SQL text here is a fixed constant.
	 */
	private static final String COLUMNS_START = """
			select ga.id, ga.translation_group_id, ga.status, ga.language, ga.article_type, ga.crop_id,
			       ga.crop_stage, ga.topic, ga.title,\s""";

	private static final String COLUMNS_END = """
			 as body, ga.source_name, ga.source_url,
			       ga.source_published_on, ga.author_id, ga.review_note, ga.reviewed_by, ga.reviewed_at,
			       ga.published_at, ga.created_at, ga.updated_at, ga.officer_advised,
			       ga.safety_checked_by, ga.safety_checked_at,
			       c.name_en as crop_name_en, c.name_si as crop_name_si, c.name_ta as crop_name_ta,
			       array(select gad.district_id from guidance_article_districts gad
			             where gad.article_id = ga.id order by gad.district_id) as district_ids
			from guidance_articles ga
			    left join crops c on c.id = ga.crop_id
			""";

	private static final String SELECT_ONE = COLUMNS_START + "ga.body" + COLUMNS_END + "where ga.id = :id";

	/** Locks only the article row, not the crop, while a review step changes it. */
	private static final String SELECT_FOR_UPDATE = SELECT_ONE + "\nfor update of ga";

	/**
	 * Locks every version of an article, always in the same order, so two administrators
	 * who change different versions wait for each other and never block each other.
	 */
	private static final String LOCK_VERSIONS = """
			select ga.id
			from guidance_articles ga
			where ga.translation_group_id = (select one.translation_group_id from guidance_articles one
			                                 where one.id = :id)
			order by ga.id
			for update of ga
			""";

	private static final String SELECT_VERSIONS = COLUMNS_START + "ga.body" + COLUMNS_END + """
			where ga.translation_group_id = (select one.translation_group_id from guidance_articles one
			                                 where one.id = :id)
			order by ga.id
			""";

	private static final String SELECT_VERSION_LIST = """
			select id, language, status
			from guidance_articles
			where translation_group_id = :group
			order by language, id
			""";

	private static final String SAVE_SAFETY_CHECK = """
			update guidance_articles
			set safety_checked_by = cast(:checkedBy as bigint),
			    safety_checked_at = case when cast(:checkedBy as bigint) is not null then now() end
			where id = :id
			""";

	private static final String LIST_FILTER = """
			where (cast(:status as varchar) is null or ga.status = :status)
			  and (cast(:authorId as bigint) is null or ga.author_id = :authorId)
			""";

	/** Every version of every article, newest change first. */
	private static final String SELECT_PAGE = COLUMNS_START + "null" + COLUMNS_END + LIST_FILTER + """
			order by ga.updated_at desc, ga.id desc
			limit :limit offset :offset
			""";

	private static final String COUNT = "select count(*) from guidance_articles ga\n" + LIST_FILTER;

	private static final String INSERT_DRAFT = """
			insert into guidance_articles (article_type, crop_id, crop_stage, topic, translation_group_id, language,
			                               title, body, source_name, source_url, source_published_on, author_id,
			                               officer_advised, status)
			values (:articleType, :cropId, :cropStage, :topic, :group, :language, :title, :body, :sourceName,
			        :sourceUrl, :sourcePublishedOn, :authorId, :officerAdvised, 'DRAFT')
			returning id
			""";

	/** Changes the content of a draft or an article in review. */
	private static final String UPDATE_CONTENT = """
			update guidance_articles
			set article_type = :articleType, crop_id = :cropId, crop_stage = :cropStage, topic = :topic,
			    language = :language, title = :title, body = :body, source_name = :sourceName,
			    source_url = :sourceUrl, source_published_on = :sourcePublishedOn,
			    officer_advised = :officerAdvised, updated_at = now()
			where id = :id
			""";

	/**
	 * Corrects a published article. The one who corrects it is its new reviewer; the
	 * first publish date stays.
	 */
	private static final String CORRECT = """
			update guidance_articles
			set article_type = :articleType, crop_id = :cropId, crop_stage = :cropStage, topic = :topic,
			    title = :title, body = :body, source_name = :sourceName, source_url = :sourceUrl,
			    source_published_on = :sourcePublishedOn, officer_advised = :officerAdvised,
			    reviewed_by = :reviewerId, reviewed_at = now(), updated_at = now()
			where id = :id
			""";

	private static final String SUBMIT = """
			update guidance_articles
			set status = 'IN_REVIEW', review_note = null, updated_at = now()
			where id = :id
			""";

	private static final String SEND_BACK = """
			update guidance_articles
			set status = 'DRAFT', review_note = :note, updated_at = now()
			where id = :id
			""";

	/**
	 * Publishes an article in review. {@code coalesce} keeps the first publish date, as
	 * the story asks ("source and publication date are kept").
	 */
	private static final String PUBLISH = """
			update guidance_articles
			set status = 'PUBLISHED', review_note = null, reviewed_by = :reviewerId, reviewed_at = now(),
			    published_at = coalesce(published_at, now()), updated_at = now()
			where id = :id
			""";

	private static final String ARCHIVE = """
			update guidance_articles
			set status = 'ARCHIVED', updated_at = now()
			where id = :id
			""";

	private static final String CROP_ACTIVE = "select exists (select 1 from crops where id = :id and is_active)";

	private static final String SELECT_CROPS = """
			select c.id, c.name_en, c.name_si, c.name_ta
			from crops c
			where c.is_active
			order by c.name_en, c.id
			""";

	private final JdbcClient jdbc;

	GuidanceReviewQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * One page of articles, newest change first.
	 * @param status only this status, or null for all of them
	 * @param authorId only what this user wrote, or null for every writer
	 */
	public List<AdminArticleRow> findPage(ArticleStatus status, Long authorId, int limit, long offset) {
		return this.jdbc.sql(SELECT_PAGE)
			.param("status", name(status))
			.param("authorId", authorId)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	/** How many articles {@link #findPage} can list. */
	public long count(ArticleStatus status, Long authorId) {
		return this.jdbc.sql(COUNT)
			.param("status", name(status))
			.param("authorId", authorId)
			.query(Long.class)
			.single();
	}

	/** An article in any status, or empty when there is none. */
	public Optional<AdminArticleRow> find(long id) {
		return this.jdbc.sql(SELECT_ONE).param("id", id).query((row, number) -> toRow(row)).optional();
	}

	/**
	 * An article in any status, locked until the transaction ends. Must be called inside
	 * a transaction.
	 */
	public Optional<AdminArticleRow> findForUpdate(long id) {
		return this.jdbc.sql(SELECT_FOR_UPDATE).param("id", id).query((row, number) -> toRow(row)).optional();
	}

	/**
	 * Every version of the article with this ID, in any language and status, locked until
	 * the transaction ends. Empty when there is no such article. Must be called inside a
	 * transaction.
	 * <p>
	 * They are read after the lock, so the result has what another administrator saved
	 * while this one waited, also a version that was just added.
	 */
	public List<AdminArticleRow> findVersionsForUpdate(long id) {
		this.jdbc.sql(LOCK_VERSIONS).param("id", id).query(Long.class).list();
		return this.jdbc.sql(SELECT_VERSIONS).param("id", id).query((row, number) -> toRow(row)).list();
	}

	/** The versions of an article, in any status, without their text. */
	public List<Version> findVersions(UUID group) {
		return this.jdbc.sql(SELECT_VERSION_LIST)
			.param("group", group)
			.query((row, number) -> new Version(row.getLong("id"), GuidanceLanguage.valueOf(row.getString("language")),
					ArticleStatus.valueOf(row.getString("status"))))
			.list();
	}

	/**
	 * Saves who confirmed the wording of a version, now; null when nobody confirmed the
	 * wording it has.
	 */
	public void saveSafetyCheck(long id, Long checkedBy) {
		Map<String, Object> params = new HashMap<>();
		params.put("id", id);
		params.put("checkedBy", checkedBy);
		this.jdbc.sql(SAVE_SAFETY_CHECK).params(params).update();
	}

	/**
	 * Saves a new draft and returns its ID.
	 * @param group a new ID for a new article, or the group of the article it translates
	 */
	public long insertDraft(ArticleContent content, GuidanceLanguage language, UUID group, long authorId) {
		Map<String, Object> params = contentParams(content);
		params.put("group", group);
		params.put("language", language.name());
		params.put("authorId", authorId);
		return this.jdbc.sql(INSERT_DRAFT).params(params).query(Long.class).single();
	}

	/** Saves the content of a version; its status and review details stay. */
	public void updateContent(long id, ArticleContent content, GuidanceLanguage language) {
		Map<String, Object> params = contentParams(content);
		params.put("id", id);
		params.put("language", language.name());
		this.jdbc.sql(UPDATE_CONTENT).params(params).update();
	}

	/** Corrects a published article; it stays published. */
	public void correct(long id, ArticleContent content, long reviewerId) {
		Map<String, Object> params = contentParams(content);
		params.put("id", id);
		params.put("reviewerId", reviewerId);
		this.jdbc.sql(CORRECT).params(params).update();
	}

	public void submit(long id) {
		this.jdbc.sql(SUBMIT).param("id", id).update();
	}

	public void sendBack(long id, String note) {
		this.jdbc.sql(SEND_BACK).param("id", id).param("note", note).update();
	}

	public void publish(long id, long reviewerId) {
		this.jdbc.sql(PUBLISH).param("id", id).param("reviewerId", reviewerId).update();
	}

	public void archive(long id) {
		this.jdbc.sql(ARCHIVE).param("id", id).update();
	}

	/** Whether a crop with this ID exists and was not deactivated (ATC-098). */
	public boolean isActiveCrop(int cropId) {
		return Boolean.TRUE.equals(this.jdbc.sql(CROP_ACTIVE).param("id", cropId).query(Boolean.class).single());
	}

	/** Every active crop, by English name, for the article form. */
	public List<GuidanceQueries.CropOption> findCrops() {
		return this.jdbc.sql(SELECT_CROPS)
			.query((row, number) -> new GuidanceQueries.CropOption(row.getInt("id"), row.getString("name_en"),
					row.getString("name_si"), row.getString("name_ta")))
			.list();
	}

	private static String name(Enum<?> value) {
		return (value != null) ? value.name() : null;
	}

	private static Map<String, Object> contentParams(ArticleContent content) {
		// HashMap, because Map.of does not allow null values
		Map<String, Object> params = new HashMap<>();
		params.put("articleType", content.articleType().name());
		params.put("cropId", content.cropId());
		params.put("cropStage", name(content.cropStage()));
		params.put("topic", content.topic().name());
		params.put("title", content.title());
		params.put("body", content.body());
		params.put("sourceName", content.sourceName());
		params.put("sourceUrl", content.sourceUrl());
		params.put("sourcePublishedOn", content.sourcePublishedOn());
		params.put("officerAdvised", content.officerAdvised());
		return params;
	}

	private static AdminArticleRow toRow(ResultSet row) throws SQLException {
		String stage = row.getString("crop_stage");
		ArticleContent content = new ArticleContent(ArticleType.valueOf(row.getString("article_type")),
				row.getObject("crop_id", Integer.class), (stage != null) ? CropStage.valueOf(stage) : null,
				GuidanceTopic.valueOf(row.getString("topic")), row.getString("title"), row.getString("body"),
				row.getString("source_name"), row.getString("source_url"),
				row.getObject("source_published_on", LocalDate.class), districtIds(row.getArray("district_ids")),
				row.getBoolean("officer_advised"));
		return new AdminArticleRow(row.getLong("id"), row.getObject("translation_group_id", UUID.class),
				ArticleStatus.valueOf(row.getString("status")), GuidanceLanguage.valueOf(row.getString("language")),
				content, row.getString("crop_name_en"), row.getString("crop_name_si"), row.getString("crop_name_ta"),
				row.getObject("author_id", Long.class), row.getString("review_note"),
				row.getObject("reviewed_by", Long.class), instant(row, "reviewed_at"), instant(row, "published_at"),
				instant(row, "created_at"), instant(row, "updated_at"), row.getObject("safety_checked_by", Long.class),
				instant(row, "safety_checked_at"));
	}

	private static List<Integer> districtIds(Array array) throws SQLException {
		if (array == null) {
			return List.of();
		}
		return Arrays.stream((Object[]) array.getArray()).map((id) -> ((Number) id).intValue()).toList();
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
		return (value != null) ? value.toInstant() : null;
	}

	/** One language version of an article. */
	public record Version(long id, GuidanceLanguage language, ArticleStatus status) {

	}

}
