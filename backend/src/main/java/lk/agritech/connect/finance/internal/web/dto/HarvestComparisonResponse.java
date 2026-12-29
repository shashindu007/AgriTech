package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.CropYield;
import lk.agritech.connect.finance.internal.domain.HarvestComparison;
import lk.agritech.connect.finance.internal.domain.HarvestComparison.State;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * What the farmer expected to harvest and what was harvested (ATC-029), both in the unit
 * of the expected harvest.
 */
@Schema(description = "The expected harvest, which is an estimate of the farmer, next to the actual one.")
public record HarvestComparisonResponse(
		@Schema(description = "Only COMPARED has a harvested quantity and a difference.") State state,
		@Schema(nullable = true, description = "Null when the farmer did not save one.") BigDecimal expected,
		@Schema(nullable = true) TranslatedNames unit,
		@Schema(nullable = true, description = "All harvests together, also what was lost.") BigDecimal harvested,
		@Schema(nullable = true, description = "The part of the harvest that was lost.") BigDecimal lost,
		@Schema(nullable = true,
				description = "Harvested minus expected; below 0 is less than expected.") BigDecimal difference) {

	public static HarvestComparisonResponse of(CropYield yield) {
		HarvestComparison comparison = HarvestComparison.of(yield);
		boolean compared = comparison.state() == State.COMPARED;
		return new HarvestComparisonResponse(comparison.state(), yield.expected(), yield.unit(),
				compared ? yield.harvested() : null, compared ? yield.lost() : null, comparison.difference());
	}

}
