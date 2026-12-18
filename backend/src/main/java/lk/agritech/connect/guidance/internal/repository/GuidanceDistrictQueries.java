package lk.agritech.connect.guidance.internal.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The districts an article is meant for (ATC-043), with plain SQL. District names come
 * from the {@code districts} table of the shared module, read in SQL only, as the prices
 * module does. Values from the user are always parameters, never part of the SQL text.
 */
@Repository
public class GuidanceDistrictQueries {

	private static final String DISTRICT_COLUMNS = "d.id, d.name_en, d.name_si, d.name_ta";

	private static final String SELECT_TAGS = "select gad.article_id, " + DISTRICT_COLUMNS + """

			from guidance_article_districts gad
			    join districts d on d.id = gad.district_id
			where gad.article_id in (:articleIds)
			order by gad.article_id, d.id
			""";

	/** In the official order (by province), as the districts list has them. */
	private static final String SELECT_ALL = "select " + DISTRICT_COLUMNS + " from districts d order by d.id";

	/**
	 * Districts that have published guidance, so the district filter never offers an
	 * empty choice.
	 */
	private static final String SELECT_WITH_PUBLISHED = "select " + DISTRICT_COLUMNS + """

			from districts d
			where exists (select 1
			              from guidance_article_districts gad
			                  join guidance_articles ga on ga.id = gad.article_id
			              where gad.district_id = d.id and ga.status = 'PUBLISHED')
			order by d.id
			""";

	private static final String COUNT_KNOWN = "select count(*) from districts where id in (:ids)";

	private static final String DELETE_TAGS = "delete from guidance_article_districts where article_id = :articleId";

	private static final String INSERT_TAG = """
			insert into guidance_article_districts (article_id, district_id)
			values (:articleId, :districtId)
			""";

	private final JdbcClient jdbc;

	GuidanceDistrictQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The districts of each of these articles, by article ID. An article without
	 * districts is not in the map.
	 */
	public Map<Long, List<DistrictTag>> findTags(Collection<Long> articleIds) {
		Map<Long, List<DistrictTag>> tags = new LinkedHashMap<>();
		if (articleIds.isEmpty()) {
			return tags;
		}
		this.jdbc.sql(SELECT_TAGS).param("articleIds", articleIds).query((row) -> {
			tags.computeIfAbsent(row.getLong("article_id"), (id) -> new ArrayList<>())
				.add(new DistrictTag(row.getInt("id"), row.getString("name_en"), row.getString("name_si"),
						row.getString("name_ta")));
		});
		return tags;
	}

	/** The districts of one article, in the official order. */
	public List<DistrictTag> findTags(long articleId) {
		return findTags(List.of(articleId)).getOrDefault(articleId, List.of());
	}

	/** All 25 districts, for the article form. */
	public List<DistrictTag> findAll() {
		return this.jdbc.sql(SELECT_ALL)
			.query((row, number) -> new DistrictTag(row.getInt("id"), row.getString("name_en"),
					row.getString("name_si"), row.getString("name_ta")))
			.list();
	}

	/** Districts with published guidance, for the district filter. */
	public List<DistrictTag> findWithPublishedGuidance() {
		return this.jdbc.sql(SELECT_WITH_PUBLISHED)
			.query((row, number) -> new DistrictTag(row.getInt("id"), row.getString("name_en"),
					row.getString("name_si"), row.getString("name_ta")))
			.list();
	}

	/** Whether every one of these IDs is a district. */
	public boolean allExist(Collection<Integer> districtIds) {
		if (districtIds.isEmpty()) {
			return true;
		}
		long known = this.jdbc.sql(COUNT_KNOWN).param("ids", districtIds).query(Long.class).single();
		return known == districtIds.size();
	}

	/** Makes these the districts of the article: any others are removed. */
	public void replace(long articleId, Collection<Integer> districtIds) {
		this.jdbc.sql(DELETE_TAGS).param("articleId", articleId).update();
		for (Integer districtId : districtIds) {
			this.jdbc.sql(INSERT_TAG).param("articleId", articleId).param("districtId", districtId).update();
		}
	}

	/** A district an article is meant for. {@code nameTa} is null until it is checked. */
	public record DistrictTag(int id, String nameEn, String nameSi, String nameTa) {

	}

}
