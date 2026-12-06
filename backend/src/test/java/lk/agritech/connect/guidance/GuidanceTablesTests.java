package lk.agritech.connect.guidance;

import java.util.UUID;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Checks the guidance migration (ATC-039, ATC-040): the database itself refuses guidance
 * that would be shown as official without a source, and repeated or unknown values.
 */
@IntegrationTest
class GuidanceTablesTests {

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
	void publishedGuidanceMustHaveASource() {
		long draft = this.data.article(GuidanceTestData.group(), "EN", "Draft", null, null, "PLANTING", "DRAFT");

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.jdbc
			.update("update guidance_articles set status = 'PUBLISHED', published_at = now() where id = ?", draft));
	}

	@Test
	void publishedGuidanceMustHaveAPublishTime() {
		long draft = this.data.article(GuidanceTestData.group(), "EN", "Draft", null, null, "PLANTING", "DRAFT");

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.jdbc
			.update("update guidance_articles set status = 'PUBLISHED', source_name = 'Test' where id = ?", draft));
	}

	@Test
	void anArticleHasOneVersionPerLanguage() {
		UUID group = GuidanceTestData.group();
		this.data.published(group, "EN", "First", null, null, "PLANTING");

		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.data.published(group, "EN", "Second", null, null, "PLANTING"));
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

}
