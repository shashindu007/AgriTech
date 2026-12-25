package lk.agritech.connect.crops.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

import lk.agritech.connect.shared.error.ConflictException;

/**
 * Business rules of a crop cycle (ATC-016, ATC-017), in one place so the request checks,
 * the service and the tests use the same rules.
 */
public final class CropCycleRules {

	private CropCycleRules() {
	}

	/**
	 * ATC-016: the expected harvest date cannot be earlier than the planting date. A
	 * missing date passes here; {@code @NotNull} on the request reports it.
	 * @param plantingDate when the crop is planted
	 * @param expectedHarvestDate when the farmer expects to harvest
	 * @return whether the dates are in a possible order
	 */
	public static boolean harvestNotBeforePlanting(LocalDate plantingDate, LocalDate expectedHarvestDate) {
		return plantingDate == null || expectedHarvestDate == null || !expectedHarvestDate.isBefore(plantingDate);
	}

	/**
	 * ATC-016: a planned quantity needs a unit. Leaving out both is allowed.
	 * @param plannedQuantity how much the farmer plans to harvest, or {@code null}
	 * @param plannedUnitId the unit of that quantity, or {@code null}
	 * @return whether a given quantity has its unit
	 */
	public static boolean quantityHasUnit(BigDecimal plannedQuantity, Short plannedUnitId) {
		return plannedQuantity == null || plannedUnitId != null;
	}

	/**
	 * ATC-017: the status a cycle has after moving to a stage. The completed stage moves
	 * the cycle to history (ATC-025).
	 * @param stage the new stage
	 * @return {@link CycleStatus#COMPLETED} for the completed stage, else
	 * {@link CycleStatus#ACTIVE}
	 */
	public static CycleStatus statusAfter(CropStage stage) {
		return (stage == CropStage.COMPLETED) ? CycleStatus.COMPLETED : CycleStatus.ACTIVE;
	}

	/**
	 * ATC-025: the status the farmer sees. A crop that still grew when its plot was
	 * removed cannot go on, so it is shown as abandoned. The saved status stays.
	 * @param saved the status in the database
	 * @param plotRemoved whether the farmer removed the plot
	 * @return the status to show
	 */
	public static CycleStatus shownStatus(CycleStatus saved, boolean plotRemoved) {
		return (plotRemoved && saved == CycleStatus.ACTIVE) ? CycleStatus.ABANDONED : saved;
	}

	/**
	 * ATC-017: only an active cycle can change stage. A completed or abandoned cycle is
	 * history and stays as it was.
	 * @param status the cycle's status now
	 * @throws ConflictException when the cycle is not active
	 */
	public static void checkStageCanChange(CycleStatus status) {
		if (status != CycleStatus.ACTIVE) {
			throw new ConflictException("This crop cycle is finished, so its stage cannot change.");
		}
	}

}
