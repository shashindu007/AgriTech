package lk.agritech.connect.marketplace.internal.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which step is possible in which status, and the collection date (ATC-070). */
class OrderStepTests {

	@Test
	void theFarmerSuggestsADateUntilTheBuyerConfirms() {
		assertThat(possibleIn(OrderStep.SUGGEST_DATE)).containsExactly(OrderStatus.OFFER_ACCEPTED,
				OrderStatus.AWAITING_CONFIRMATION);
		assertThat(OrderStep.SUGGEST_DATE.to()).isEqualTo(OrderStatus.AWAITING_CONFIRMATION);
		assertThat(OrderStep.SUGGEST_DATE.isFor(OrderSide.FARMER)).isTrue();
		assertThat(OrderStep.SUGGEST_DATE.isFor(OrderSide.BUYER)).isFalse();
	}

	@Test
	void theBuyerConfirmsOnlyWhatIsSuggested() {
		assertThat(possibleIn(OrderStep.CONFIRM_DATE)).containsExactly(OrderStatus.AWAITING_CONFIRMATION);
		assertThat(OrderStep.CONFIRM_DATE.to()).isEqualTo(OrderStatus.READY_FOR_COLLECTION);
		assertThat(OrderStep.CONFIRM_DATE.isFor(OrderSide.BUYER)).isTrue();
		assertThat(OrderStep.CONFIRM_DATE.isFor(OrderSide.FARMER)).isFalse();
	}

	@ParameterizedTest
	@EnumSource(OrderSide.class)
	void eitherSideAgreesOnTheFinalQuantityWhenTheProduceIsReady(OrderSide side) {
		assertThat(possibleIn(OrderStep.SUGGEST_QUANTITY)).containsExactly(OrderStatus.READY_FOR_COLLECTION);
		assertThat(OrderStep.SUGGEST_QUANTITY.to()).isEqualTo(OrderStatus.READY_FOR_COLLECTION);
		assertThat(OrderStep.SUGGEST_QUANTITY.isFor(side)).isTrue();
		assertThat(possibleIn(OrderStep.COMPLETE)).containsExactly(OrderStatus.READY_FOR_COLLECTION);
		assertThat(OrderStep.COMPLETE.to()).isEqualTo(OrderStatus.COMPLETED);
		assertThat(OrderStep.COMPLETE.isFor(side)).isTrue();
	}

	@ParameterizedTest
	@EnumSource(OrderSide.class)
	void eitherSideCancelsUntilTheOrderIsCompleted(OrderSide side) {
		assertThat(possibleIn(OrderStep.CANCEL)).containsExactly(OrderStatus.OFFER_ACCEPTED,
				OrderStatus.AWAITING_CONFIRMATION, OrderStatus.READY_FOR_COLLECTION);
		assertThat(OrderStep.CANCEL.to()).isEqualTo(OrderStatus.CANCELLED);
		assertThat(OrderStep.CANCEL.isFor(side)).isTrue();
	}

	@ParameterizedTest
	@CsvSource({ "2026-12-23, false", "2026-12-24, true", "2027-12-24, true", "2027-12-25, false" })
	void theDateIsFromTodayInSriLankaToAYearFromNow(LocalDate date, boolean fits) {
		// 19:00 UTC on the 23rd is already 00:30 on the 24th in Sri Lanka
		assertThat(CollectionDate.fits(date, Instant.parse("2026-12-23T19:00:00Z"))).isEqualTo(fits);
	}

	private static Stream<OrderStatus> possibleIn(OrderStep step) {
		return EnumSet.allOf(OrderStatus.class).stream().filter(step::isPossibleIn);
	}

}
