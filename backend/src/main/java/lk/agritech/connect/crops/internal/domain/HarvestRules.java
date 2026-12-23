package lk.agritech.connect.crops.internal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import lk.agritech.connect.shared.error.ConflictException;

/**
 * Business rules of an actual harvest (ATC-022), in one place so the request checks, the
 * service and the tests use the same rules. The expected harvest is the planned quantity
 * of the crop cycle (ATC-021), see {@link CropCycleRules}.
 */
public final class HarvestRules {

	/** The units table kind whose base unit is the kilogram. */
	public static final String WEIGHT_KIND = "WEIGHT";

	private HarvestRules() {
	}

	/**
	 * A harvest date is not before the planting date and not after today: an actual
	 * harvest has already happened. A missing date passes here; {@code @NotNull} reports
	 * it.
	 * @param harvestDate when the crop was harvested
	 * @param plantingDate when the cycle was planted
	 * @param today today in Sri Lanka
	 * @return whether the date is possible
	 */
	public static boolean dateFits(LocalDate harvestDate, LocalDate plantingDate, LocalDate today) {
		if (harvestDate == null) {
			return true;
		}
		return !harvestDate.isBefore(plantingDate) && !harvestDate.isAfter(today);
	}

	/**
	 * The loss is optional; when given it is a valid quantity and not more than the
	 * harvested quantity.
	 * @param quantity the harvested quantity
	 * @param lossQuantity the part that was lost, or {@code null}
	 * @return whether the loss can be saved
	 */
	public static boolean lossFits(BigDecimal quantity, BigDecimal lossQuantity) {
		if (lossQuantity == null || quantity == null) {
			return true;
		}
		return Amounts.isValidQuantity(lossQuantity) && lossQuantity.compareTo(quantity) <= 0;
	}

	/**
	 * What is left to sell: the quantity, less the loss and what is already in listings.
	 * @param quantity the harvested quantity
	 * @param lossQuantity the part that was lost, or {@code null}
	 * @param quantityCommitted the part already put in listings
	 * @return the quantity still free for a new listing
	 */
	public static BigDecimal available(BigDecimal quantity, BigDecimal lossQuantity, BigDecimal quantityCommitted) {
		return quantity.subtract(orZero(lossQuantity)).subtract(quantityCommitted);
	}

	/**
	 * A changed harvest must still cover what is already in listings (the database CHECK
	 * {@code quantity_committed <= quantity - loss_quantity}). Checked first, so the
	 * farmer gets a clear message instead of a database error.
	 * @throws ConflictException when the new quantity and loss leave less than is listed
	 */
	public static void checkCoversCommitted(BigDecimal quantity, BigDecimal lossQuantity,
			BigDecimal quantityCommitted) {
		if (available(quantity, lossQuantity, quantityCommitted).signum() < 0) {
			throw new ConflictException(quantityCommitted.stripTrailingZeros().toPlainString()
					+ " of this harvest is already in listings. Enter a quantity that covers it, or change the "
					+ "listings first.");
		}
	}

	/**
	 * The quantity in kilograms, for totals across units ({@code harvests.quantity_kg}).
	 * @param quantity the quantity in its unit
	 * @param unitKind the kind of the unit, from the units table
	 * @param toBaseFactor the unit's factor to its base unit
	 * @return the kilograms, or {@code null} when the unit is not a weight (for example
	 * pieces), because a count cannot be turned into kilograms
	 */
	public static BigDecimal toKilograms(BigDecimal quantity, String unitKind, BigDecimal toBaseFactor) {
		if (!WEIGHT_KIND.equals(unitKind)) {
			return null;
		}
		return quantity.multiply(toBaseFactor).setScale(3, RoundingMode.HALF_UP);
	}

	private static BigDecimal orZero(BigDecimal value) {
		return (value != null) ? value : BigDecimal.ZERO;
	}

}
