package lk.agritech.connect.crops;

import java.math.BigDecimal;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * What a farmer expected of a crop and what was harvested (ATC-029). Quantities are in
 * the unit of the expected harvest. Only units of the same kind can be turned into each
 * other: tonnes into kilograms, but never pieces into kilograms.
 *
 * @param expected what the farmer planned, or null when it was not saved; then the unit,
 * the harvested quantity and the loss are null too
 * @param harvestCount how many harvests were saved
 * @param otherUnitCount how many of them are in a unit that cannot be compared; they are
 * not in the harvested quantity
 * @param harvested everything harvested, also what was lost later; 0 without a harvest
 * @param lost the part of it that was lost; 0 when nothing was
 */
public record CropYield(long cropCycleId, BigDecimal expected, TranslatedNames unit, int harvestCount,
		int otherUnitCount, BigDecimal harvested, BigDecimal lost) {

}
