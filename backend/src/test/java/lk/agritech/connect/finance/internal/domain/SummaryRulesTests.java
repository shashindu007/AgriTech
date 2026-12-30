package lk.agritech.connect.finance.internal.domain;

import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which days a money summary takes (ATC-030). */
class SummaryRulesTests {

	@ParameterizedTest
	@CsvSource({ "2026-12-01, 2026-12-31", "2026-12-05, 2026-12-05", "2022-01-01, 2026-12-31", "2000-01-01, 2000-01-02",
			"2100-12-30, 2100-12-31" })
	void takesUpToFiveYears(LocalDate from, LocalDate to) {
		assertThat(SummaryRules.checkDays(from, to)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "1999-12-31, 2000-01-02, from", "2101-01-01, 2101-01-02, from", "2026-01-01, 2101-01-01, to",
			"2026-12-02, 2026-12-01, to", "2022-01-01, 2027-01-01, to" })
	void namesTheFieldThatIsWrong(LocalDate from, LocalDate to, String field) {
		assertThat(SummaryRules.checkDays(from, to)).singleElement()
			.satisfies((problem) -> assertThat(problem.field()).isEqualTo(field));
	}

}
