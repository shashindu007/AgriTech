package lk.agritech.connect.guidance.internal.domain;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** When Sinhala wording must be checked, and what language versions share (ATC-046). */
class SafetyWordingTests {

	@ParameterizedTest
	@CsvSource({ "SI,PEST_DISEASE,false,true", "SI,SAFE_HANDLING,false,true", "SI,PLANTING,true,true",
			"SI,PLANTING,false,false", "EN,PEST_DISEASE,true,false" })
	void onlySinhalaSafetyArticlesNeedTheCheck(GuidanceLanguage language, GuidanceTopic topic, boolean officerAdvised,
			boolean needed) {
		assertThat(SafetyWording.isCheckNeeded(language, content(topic, "Title", "Source", officerAdvised)))
			.isEqualTo(needed);
	}

	@Test
	void versionsShareTagsButNotTextOrSource() {
		ArticleContent english = content(GuidanceTopic.PLANTING, "English", "Source", false);
		ArticleContent sinhala = content(GuidanceTopic.PLANTING, "Sinhala", "Other source", false);
		ArticleContent harvest = content(GuidanceTopic.HARVEST, "English", "Source", false);

		assertThat(english.hasSameTags(sinhala)).isTrue();
		assertThat(english.hasSameWording(sinhala)).isFalse();
		assertThat(english.hasSameTags(harvest)).isFalse();
		assertThat(english.hasSameWording(harvest)).isTrue();
		assertThat(sinhala.withTagsOf(harvest))
			.isEqualTo(content(GuidanceTopic.HARVEST, "Sinhala", "Other source", false));
	}

	private static ArticleContent content(GuidanceTopic topic, String title, String source, boolean officerAdvised) {
		return new ArticleContent(ArticleType.GUIDE, null, null, topic, title, "Test step 1.", source, null, null,
				List.of(), officerAdvised);
	}

}
