package lk.agritech.connect.inputshop.internal.domain;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which steps a dealer can take with an order or enquiry (ATC-083). */
class InputOrderTests {

	private static final Instant NOW = Instant.parse("2026-12-30T06:00:00Z");

	@ParameterizedTest
	@CsvSource(textBlock = """
			ORDER,   NEW,       CONFIRMED CANCELLED
			ORDER,   CONFIRMED, READY CANCELLED
			ORDER,   READY,     COMPLETED CANCELLED
			ORDER,   COMPLETED, ''
			ORDER,   CANCELLED, ''
			ENQUIRY, NEW,       COMPLETED CANCELLED
			ENQUIRY, COMPLETED, ''
			ENQUIRY, CANCELLED, ''
			""")
	void onlyTheseStepsArePossible(InputOrderKind kind, InputOrderStatus status, String expected) {
		InputOrder order = order(kind, status);
		List<InputOrderStatus> next = Stream.of(expected.split(" "))
			.filter((name) -> !name.isEmpty())
			.map(InputOrderStatus::valueOf)
			.toList();

		assertThat(order.nextStatuses()).isEqualTo(next);
		for (InputOrderStatus each : InputOrderStatus.values()) {
			assertThat(order.change(new InputOrderStatusChange(status, each, "Test reason"), NOW).isPresent())
				.isEqualTo(next.contains(each));
		}
	}

	@Test
	void aStepSaysWhatHappened() {
		InputOrder order = order(InputOrderKind.ORDER, InputOrderStatus.NEW);

		assertThat(order
			.change(new InputOrderStatusChange(InputOrderStatus.NEW, InputOrderStatus.CANCELLED, " Sold out "), NOW))
			.contains(new InputOrderStatusChanged(order, InputOrderStatus.CANCELLED, "Sold out", NOW));
	}

	@Test
	void nothingHappensWhenTheDealerSawAnEarlierStatus() {
		InputOrder order = order(InputOrderKind.ORDER, InputOrderStatus.CONFIRMED);

		assertThat(
				order.change(new InputOrderStatusChange(InputOrderStatus.NEW, InputOrderStatus.CANCELLED, "Late"), NOW))
			.isEmpty();
	}

	@Test
	void cancellingNeedsAReason() {
		for (String reason : new String[] { null, "", "  " }) {
			assertThat(
					new InputOrderStatusChange(InputOrderStatus.NEW, InputOrderStatus.CANCELLED, reason).lacksReason())
				.isTrue();
		}
		assertThat(
				new InputOrderStatusChange(InputOrderStatus.NEW, InputOrderStatus.CANCELLED, "Sold out").lacksReason())
			.isFalse();
	}

	@ParameterizedTest
	@EnumSource(value = InputOrderStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "CANCELLED")
	void everyOtherStepHasNoReason(InputOrderStatus next) {
		InputOrderStatusChange change = new InputOrderStatusChange(InputOrderStatus.NEW, next, "Nobody would see it");

		assertThat(change.lacksReason()).isFalse();
		assertThat(change.reason()).isNull();
	}

	private static InputOrder order(InputOrderKind kind, InputOrderStatus status) {
		return new InputOrder(1, 2, 3, kind, status);
	}

}
