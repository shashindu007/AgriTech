package lk.agritech.connect.guidance;

import java.util.Locale;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Adds made-up crops and guidance for tests. The article text is clearly test text, never
 * real farming advice (docs/rules/README.md: never invent advice, amounts or doses).
 */
class GuidanceTestData {

	static final String SOURCE = "Test source";

	private static final String ADMIN_EMAIL = "test.guidance.admin@example.com";

	private static final String OFFICER_EMAIL = "@guidance-test.example.com";

	/**
	 * A made-up reviewer. reviewed_by gets its foreign key when the users table exists.
	 */
	static final long REVIEWER = 1;

	/** When test guidance was published; publishing saves the row at the same time. */
	static final String PUBLISHED_AT = "2026-11-01T08:00:00+05:30";

	private final JdbcTemplate jdbc;

	GuidanceTestData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	int crop(String nameEn, String nameSi) {
		return this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, category) values (?, ?, 'VEGETABLE') returning id", Integer.class,
				nameEn, nameSi);
	}

	/** Deactivates a crop, as an administrator can (ATC-098). */
	void deactivateCrop(int id) {
		this.jdbc.update("update crops set is_active = false where id = ?", id);
	}

	/** A new translation group: one article, in one or more languages. */
	static UUID group() {
		return UUID.randomUUID();
	}

	/** Adds one published version of an article and returns its ID. */
	long published(UUID group, String language, String title, Integer cropId, String stage, String topic) {
		return article(group, language, title, cropId, stage, topic, "PUBLISHED");
	}

	/**
	 * Adds one version of an article with any status and returns its ID. A published one
	 * is reviewed and has a source and a publish time, as the database asks (ATC-040).
	 */
	long article(UUID group, String language, String title, Integer cropId, String stage, String topic, String status) {
		boolean published = "PUBLISHED".equals(status);
		String publishedAt = published ? PUBLISHED_AT : null;
		return this.jdbc.queryForObject("""
				insert into guidance_articles (article_type, crop_id, crop_stage, topic, translation_group_id, language,
				                               title, body, source_name, source_url, source_published_on, status,
				                               reviewed_by, reviewed_at, published_at, updated_at)
				values ('GUIDE', ?, ?, ?, ?, ?, ?, ?, ?, 'https://example.org/test', date '2026-10-01', ?, ?,
				        cast(? as timestamptz), cast(? as timestamptz), coalesce(cast(? as timestamptz), now()))
				returning id
				""", Long.class, cropId, stage, topic, group, language, title, "Test step 1.\nTest step 2.",
				published ? SOURCE : null, status, published ? REVIEWER : null, publishedAt, publishedAt, publishedAt);
	}

	/**
	 * Saves an article again at the given time, as a correction after publishing does.
	 */
	void correctedAt(long id, String time) {
		this.jdbc.update("update guidance_articles set updated_at = cast(? as timestamptz) where id = ?", time, id);
	}

	/** Tags an article with districts (ATC-043). IDs are fixed: 4 Kandy, 5 Matale. */
	void tagDistricts(long id, int... districtIds) {
		for (int districtId : districtIds) {
			this.jdbc.update("insert into guidance_article_districts (article_id, district_id) values (?, ?)", id,
					districtId);
		}
	}

	/** Ticks "contact an officer" for an article (ATC-044). */
	void adviseOfficer(long id) {
		this.jdbc.update("update guidance_articles set officer_advised = true where id = ?", id);
	}

	/**
	 * A made-up administrator, for the columns that point to users (safety_checked_by).
	 * The roles come from the access token, so no user_roles row is needed.
	 * @return the ID of the new user
	 */
	long admin() {
		return this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash)
				values ('Test Guidance Admin', ?, 'not-a-real-hash') returning id
				""", Long.class, ADMIN_EMAIL);
	}

	/** A made-up officer whom an administrator approved (ATC-090). */
	long officer(String name) {
		long id = this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash)
				values (?, ?, 'not-a-real-hash') returning id
				""", Long.class, name, name.toLowerCase(Locale.ROOT).replace(' ', '-') + OFFICER_EMAIL);
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				select ?, id, 'APPROVED', now() from roles where code = 'OFFICER'
				""", id);
		return id;
	}

	/**
	 * Removes every row the tests added, children first. Only the guidance test user is
	 * removed, so the test users of other modules are left alone.
	 */
	void deleteAll() {
		this.jdbc.update("delete from guidance_article_districts");
		this.jdbc.update("delete from guidance_articles");
		this.jdbc.update("delete from crops");
		this.jdbc.update("""
				delete from verification_requests where user_id in (select id from users where email like ?)
				""", "%" + OFFICER_EMAIL);
		this.jdbc.update("delete from users where email = ? or email like ?", ADMIN_EMAIL, "%" + OFFICER_EMAIL);
	}

}
