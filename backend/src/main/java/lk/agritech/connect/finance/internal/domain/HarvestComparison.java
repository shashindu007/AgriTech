package lk.agritech.connect.finance.internal.domain;

import java.math.BigDecimal;

import lk.agritech.connect.crops.CropYield;

/**
 * The expected harvest of a crop next to the actual one (ATC-029). There are numbers only
 * when both are known and can be compared; a part of the harvest is never shown as all of
 * it.
 *
 * @param difference harvested minus expected, so below 0 is less than expected; null when
 * there is nothing to compare
 */
public record HarvestComparison(State state, BigDecimal difference) {

	/** Whether the two can be compared, and if not, why. */
	public enum State {

		/** The farmer did not say what to expect. */
		NO_EXPECTATION,

		/** No harvest was saved. */
		NO_HARVEST,

		/** A harvest is in another kind of unit, for example pieces and not kilograms. */
		DIFFERENT_UNITS,

		COMPARED

	}

	public static HarvestComparison of(CropYield yield) {
		State state = stateOf(yield);
		return new HarvestComparison(state,
				(state == State.COMPARED) ? yield.harvested().subtract(yield.expected()) : null);
	}

	private static State stateOf(CropYield yield) {
		if (yield.expected() == null) {
			return State.NO_EXPECTATION;
		}
		if (yield.harvestCount() == 0) {
			return State.NO_HARVEST;
		}
		return (yield.otherUnitCount() > 0) ? State.DIFFERENT_UNITS : State.COMPARED;
	}

}
