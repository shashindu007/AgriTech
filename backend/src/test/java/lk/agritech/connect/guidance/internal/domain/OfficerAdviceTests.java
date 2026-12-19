package lk.agritech.connect.guidance.internal.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

import static org.assertj.core.api.Assertions.assertThat;

/** When a farmer is told to contact an agricultural officer (ATC-044). */
class OfficerAdviceTests {

	@ParameterizedTest
	@EnumSource(names = { "PEST_DISEASE", "SAFE_HANDLING" })
	void highRiskTopicsAlwaysNeedIt(GuidanceTopic topic) {
		assertThat(OfficerAdvice.isNeeded(topic, false)).isTrue();
		assertThat(OfficerAdvice.isNeeded(topic, true)).isTrue();
	}

	@ParameterizedTest
	@EnumSource(names = { "PEST_DISEASE", "SAFE_HANDLING" }, mode = Mode.EXCLUDE)
	void otherTopicsNeedItOnlyWhenTheWriterSaysSo(GuidanceTopic topic) {
		assertThat(OfficerAdvice.isNeeded(topic, false)).isFalse();
		assertThat(OfficerAdvice.isNeeded(topic, true)).isTrue();
	}

}
