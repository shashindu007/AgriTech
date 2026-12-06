package lk.agritech.connect.guidance;

import java.sql.Timestamp;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Adds made-up crops and guidance for tests. The article text is clearly test text, never
 * real farming advice (docs/rules/README.md: never invent advice, amounts or doses).
 */
class GuidanceTestData {

	static final String SOURCE = "Test source";

	private final JdbcTemplate jdbc;

	GuidanceTestData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	int crop(String nameEn, String nameSi) {
		return this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values (?, ?, 'VEGETABLE') returning id", Integer.class,
				nameEn, nameSi);
	}

	/** A new translation group: one article, in one or more languages. */
	static UUID group() {
		return UUID.randomUUID();
	}

	/** Adds one published version of an article and returns its ID. */
	long published(UUID group, String language, String title, Integer cropId, String stage, String topic) {
		return article(group, language, title, cropId, stage, topic, "PUBLISHED");
	}

	/** Adds one version of an article with any status and returns its ID. */
	long article(UUID group, String language, String title, Integer cropId, String stage, String topic, String status) {
		boolean published = "PUBLISHED".equals(status);
		return this.jdbc.queryForObject("""
				insert into guidance_articles (article_type, crop_id, crop_stage, topic, translation_group_id, language,
				                               title, body, source_name, source_url, source_published_on, status,
				                               published_at)
				values ('GUIDE', ?, ?, ?, ?, ?, ?, ?, ?, 'https://example.org/test', date '2026-10-01', ?, ?)
				returning id
				""", Long.class, cropId, stage, topic, group, language, title, "Test step 1.\nTest step 2.",
				published ? SOURCE : null, status, published ? Timestamp.valueOf("2026-11-01 08:00:00") : null);
	}

	/** Removes every row the tests added, children first. */
	void deleteAll() {
		this.jdbc.update("delete from guidance_articles");
		this.jdbc.update("delete from crops");
	}

}
