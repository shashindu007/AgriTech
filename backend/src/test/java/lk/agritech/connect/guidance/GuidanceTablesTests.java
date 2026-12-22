package lk.agritech.connect.guidance;

import java.util.UUID;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Checks the guidance migrations (ATC-039, ATC-040): the database itself refuses guidance
 * that would be shown as official without a verified source (a source name and a review),
 * and repeated or unknown values.
 */
@IntegrationTest
class GuidanceTablesTests {

	private static final String SOURCE = GuidanceTestData.SOURCE;

	private static final String TIME = GuidanceTestData.PUBLISHED_AT;

	private static final Long REVIEWER = GuidanceTestData.REVIEWER;

	@Autowired
	private JdbcTemplate jdbc;

	private GuidanceTestData data;

	@BeforeEach
	void cleanUp() {
		this.data = new GuidanceTestData(this.jdbc);
		this.data.deleteAll();
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void aDraftNeedsNoSourceYet() {
		assertThatCode(
				() -> this.data.article(GuidanceTestData.group(), "EN", "Draft", null, null, "PLANTING", "DRAFT"))
			.doesNotThrowAnyException();
	}

	@Test
	void aReviewedDraftWithASourceCanBePublished() {
		long draft = draft();

		assertThatCode(() -> publish(draft, SOURCE, TIME, REVIEWER, TIME)).doesNotThrowAnyException();
	}

	@Test
	void publishedGuidanceMustHaveASource() {
		long draft = draft();

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> publish(draft, null, TIME, REVIEWER, TIME));
	}

	@Test
	void aSourceOfOnlySpacesIsNoSource() {
		long draft = draft();

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> publish(draft, "   ", TIME, REVIEWER, TIME));
	}

	@Test
	void publishedGuidanceMustHaveAPublishTime() {
		long draft = draft();

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> publish(draft, SOURCE, null, REVIEWER, TIME));
	}

	@Test
	void unreviewedGuidanceIsNeverPublished() {
		long draft = draft();

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> publish(draft, SOURCE, TIME, null, null));
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> publish(draft, SOURCE, TIME, REVIEWER, null));
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> publish(draft, SOURCE, TIME, null, TIME));
	}

	@Test
	void anArticleHasOneVersionPerLanguage() {
		UUID group = GuidanceTestData.group();
		this.data.published(group, "EN", "First", null, null, "PLANTING");

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.data.published(group, "EN", "Second", null, null, "PLANTING"));
	}

	@Test
	void anArchivedVersionFreesItsLanguage() {
		UUID group = GuidanceTestData.group();
		this.data.article(group, "SI", "Old", null, null, "PLANTING", "ARCHIVED");

		assertThatCode(() -> this.data.published(group, "SI", "New", null, null, "PLANTING"))
			.doesNotThrowAnyException();
	}

	@Test
	void aSafetyCheckIsByAKnownUser() {
		long id = draft();
		long admin = this.data.admin();

		assertThatCode(() -> this.jdbc.update(
				"update guidance_articles set safety_checked_by = ?, safety_checked_at = now() where id = ?", admin,
				id))
			.doesNotThrowAnyException();
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.jdbc.update(
				"update guidance_articles set safety_checked_by = ?, safety_checked_at = now() where id = ?",
				admin + 1000, id));
	}

	@Test
	void aSafetyCheckHasItsPersonAndTime() {
		long id = draft();
		long admin = this.data.admin();

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(
				() -> this.jdbc.update("update guidance_articles set safety_checked_by = ? where id = ?", admin, id));
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(
				() -> this.jdbc.update("update guidance_articles set safety_checked_at = now() where id = ?", id));
	}

	@Test
	void unknownTopicStageAndLanguageAreRefused() {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.data.published(GuidanceTestData.group(), "EN", "Bad topic", null, null, "WEEDING"));
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(
				() -> this.data.published(GuidanceTestData.group(), "EN", "Bad stage", null, "SOWING", "PLANTING"));
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(
				() -> this.data.published(GuidanceTestData.group(), "FR", "Bad language", null, null, "PLANTING"));
	}

	@Test
	void aSourceLinkMustBeAWebAddress() {
		long id = this.data.published(GuidanceTestData.group(), "EN", "Link", null, null, "PLANTING");

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.jdbc
			.update("update guidance_articles set source_url = 'javascript:alert(1)' where id = ?", id));
	}

	@Test
	void anArticleHasEachDistrictOnceAndOnlyRealDistricts() {
		long id = draft();
		this.data.tagDistricts(id, 4);

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.data.tagDistricts(id, 4));
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.data.tagDistricts(id, 99));
	}

	@Test
	void anArticlesDistrictsGoWithIt() {
		long id = draft();
		this.data.tagDistricts(id, 4, 5);

		this.jdbc.update("delete from guidance_articles where id = ?", id);

		assertThat(this.jdbc.queryForObject("select count(*) from guidance_article_districts where article_id = ?",
				Integer.class, id))
			.isZero();
	}

	@Test
	void aReviewNoteSaysSomethingAndIsShort() {
		long id = draft();
		String update = "update guidance_articles set review_note = ? where id = ?";

		assertThatCode(() -> this.jdbc.update(update, "Add the source date.", id)).doesNotThrowAnyException();
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.jdbc.update(update, "   ", id));
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.jdbc.update(update, "x".repeat(501), id));
	}

	private long draft() {
		return this.data.article(GuidanceTestData.group(), "EN", "Draft", null, null, "PLANTING", "DRAFT");
	}

	/** Publishes a draft with these values; null leaves one out. */
	private void publish(long id, String sourceName, String publishedAt, Long reviewedBy, String reviewedAt) {
		this.jdbc.update("""
				update guidance_articles
				set status = 'PUBLISHED', source_name = ?, published_at = cast(? as timestamptz), reviewed_by = ?,
				    reviewed_at = cast(? as timestamptz)
				where id = ?
				""", sourceName, publishedAt, reviewedBy, reviewedAt, id);
	}

}
