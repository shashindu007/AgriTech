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

import lk.agritech.connect.guidance.internal.domain.ArticleType;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceFilter;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads published guidance (ATC-039) with plain SQL. Only {@code PUBLISHED} articles are
 * ever read here: drafts and articles in review are never shown to farmers (ATC-042).
 * <p>
 * {@code updated_at} is read only when it is later than {@code published_at}: publishing
 * sets both to the same time, so only a correction after publishing is an update
 * (ATC-040). Otherwise it is read as null.
 * <p>
 * Crop names come from the {@code crops} table of the crops module, read in SQL only, as
 * the prices module does. Values from the user are always parameters, never part of the
 * SQL text (SQL injection).
 */
@Repository
public class GuidanceQueries {

	/**
	 * Topics in the order of the work on a farm, for sorting: the order of
	 * {@link GuidanceTopic}. Written out so every SQL text here is a fixed constant (a
	 * test checks it still matches the enum).
	 */
	static final String TOPIC_ORDER = "array['LAND_PREP', 'PLANTING', 'IRRIGATION', 'FERTILIZER', 'PEST_DISEASE', "
			+ "'SAFE_HANDLING', 'HARVEST']::varchar[]";

	/**
	 * The filters. Each line is skipped when its value is null; the casts tell PostgreSQL
	 * the type of a null value.
	 */
	private static final String FILTER = """
			where ga.status = 'PUBLISHED'
			  and (cast(:cropId as integer) is null or ga.crop_id = :cropId)
			  and (cast(:cropStage as varchar) is null or ga.crop_stage = :cropStage)
			  and (cast(:topic as varchar) is null or ga.topic = :topic)
			  and (cast(:districtId as integer) is null
			       or exists (select 1 from guidance_article_districts gad
			                  where gad.article_id = ga.id and gad.district_id = :districtId))
			""";

	/**
	 * One version of each article: the reader's language, else English, else Sinhala,
	 * else Tamil. So the same article never shows twice, and an article that is not
	 * translated yet is still found (ATC-046 labels it).
	 */
	private static final String PICK_ONE_LANGUAGE = """
			order by ga.translation_group_id,
			         case ga.language when cast(:language as varchar) then 0 when 'EN' then 1 when 'SI' then 2 else 3 end
			""";

	private static final String SELECT_PAGE = """
			with picked as (
			    select distinct on (ga.translation_group_id)
			           ga.translation_group_id, ga.id, ga.article_type, ga.crop_id, ga.crop_stage, ga.topic, ga.language, ga.title,
			           ga.officer_advised, ga.source_name, ga.source_url, ga.source_published_on, ga.published_at,
			           case when ga.updated_at > ga.published_at then ga.updated_at end as updated_at
			    from guidance_articles ga
			"""
			+ FILTER + PICK_ONE_LANGUAGE + """
					)
					select p.*, null as body, c.name_en as crop_name_en, c.name_si as crop_name_si,
					       c.name_ta as crop_name_ta,
					       array(select other.language
					             from guidance_articles other
					             where other.translation_group_id = p.translation_group_id
					               and other.status = 'PUBLISHED'
					             order by other.language) as languages
					from picked p
					    left join crops c on c.id = p.crop_id
					order by array_position(""" + TOPIC_ORDER + """
					, p.topic), p.title, p.id
					limit :limit offset :offset
					""";

	/** Counts articles, not language versions, so the page count fits the list. */
	private static final String COUNT = "select count(distinct ga.translation_group_id) from guidance_articles ga\n"
			+ FILTER;

	/** One published article with its text, and the languages it is published in. */
	private static final String SELECT_ONE = """
			select ga.id, ga.article_type, ga.crop_id, ga.crop_stage, ga.topic, ga.language, ga.title, ga.body,
			       ga.officer_advised, ga.source_name, ga.source_url, ga.source_published_on, ga.published_at,
			       case when ga.updated_at > ga.published_at then ga.updated_at end as updated_at,
			       c.name_en as crop_name_en, c.name_si as crop_name_si, c.name_ta as crop_name_ta,
			       array(select other.language
			             from guidance_articles other
			             where other.translation_group_id = ga.translation_group_id
			               and other.status = 'PUBLISHED'
			             order by other.language) as languages
			from guidance_articles ga
			    left join crops c on c.id = ga.crop_id
			where ga.id = :id and ga.status = 'PUBLISHED'
			""";

	/** Only published versions: a translation that is not finished is never offered. */
	private static final String SELECT_VERSIONS = """
			select other.id, other.language
			from guidance_articles ga
			    join guidance_articles other on other.translation_group_id = ga.translation_group_id
			where ga.id = :id and other.status = 'PUBLISHED'
			order by other.language
			""";

	/**
	 * Crops that have published guidance, so the crop filter never offers an empty
	 * choice.
	 */
	private static final String SELECT_FILTER_CROPS = """
			select c.id, c.name_en, c.name_si, c.name_ta
			from crops c
			where exists (select 1 from guidance_articles ga where ga.crop_id = c.id and ga.status = 'PUBLISHED')
			order by c.name_en, c.id
			""";

	private final JdbcClient jdbc;

	GuidanceQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** One page of published articles that match the filter, in the reader's language. */
	public List<GuidanceArticleRow> findPage(GuidanceFilter filter, GuidanceLanguage language, int limit, long offset) {
		return this.jdbc.sql(SELECT_PAGE)
			.params(filterParams(filter))
			.param("language", language.name())
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> toRow(row))
			.list();
	}

	/**
	 * How many articles match the filter. Uses the same conditions as {@link #findPage}.
	 */
	public long count(GuidanceFilter filter) {
		return this.jdbc.sql(COUNT).params(filterParams(filter)).query(Long.class).single();
	}

	/** A published article, or empty when there is none (or it is not published). */
	public Optional<GuidanceArticleRow> findPublished(long id) {
		return this.jdbc.sql(SELECT_ONE).param("id", id).query((row, number) -> toRow(row)).optional();
	}

	/** The published versions of an article, this one too, by language. */
	public List<Version> findPublishedVersions(long id) {
		return this.jdbc.sql(SELECT_VERSIONS)
			.param("id", id)
			.query((row, number) -> new Version(row.getLong("id"), GuidanceLanguage.valueOf(row.getString("language"))))
			.list();
	}

	/** Crops to offer in the crop filter, by English name. */
	public List<CropOption> findFilterCrops() {
		return this.jdbc.sql(SELECT_FILTER_CROPS)
			.query((row, number) -> new CropOption(row.getInt("id"), row.getString("name_en"), row.getString("name_si"),
					row.getString("name_ta")))
			.list();
	}

	private static Map<String, Object> filterParams(GuidanceFilter filter) {
		// HashMap, because Map.of does not allow null values
		Map<String, Object> params = new HashMap<>();
		params.put("cropId", filter.cropId());
		params.put("cropStage", (filter.cropStage() != null) ? filter.cropStage().name() : null);
		params.put("topic", (filter.topic() != null) ? filter.topic().name() : null);
		params.put("districtId", filter.districtId());
		return params;
	}

	private static GuidanceArticleRow toRow(ResultSet row) throws SQLException {
		String stage = row.getString("crop_stage");
		return new GuidanceArticleRow(row.getLong("id"), ArticleType.valueOf(row.getString("article_type")),
				row.getObject("crop_id", Integer.class), row.getString("crop_name_en"), row.getString("crop_name_si"),
				row.getString("crop_name_ta"), (stage != null) ? CropStage.valueOf(stage) : null,
				GuidanceTopic.valueOf(row.getString("topic")), GuidanceLanguage.valueOf(row.getString("language")),
				row.getString("title"), row.getString("body"), row.getString("source_name"),
				row.getString("source_url"), row.getObject("source_published_on", LocalDate.class),
				row.getObject("published_at", OffsetDateTime.class).toInstant(), instant(row, "updated_at"),
				languages(row.getArray("languages")), row.getBoolean("officer_advised"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
		return (value != null) ? value.toInstant() : null;
	}

	private static List<GuidanceLanguage> languages(Array array) throws SQLException {
		if (array == null) {
			return List.of();
		}
		return Arrays.stream((Object[]) array.getArray())
			.map((language) -> GuidanceLanguage.valueOf((String) language))
			.toList();
	}

	/** One published language version of an article. */
	public record Version(long id, GuidanceLanguage language) {

	}

	/** A crop for the crop filter. */
	public record CropOption(int id, String nameEn, String nameSi, String nameTa) {

	}

}
