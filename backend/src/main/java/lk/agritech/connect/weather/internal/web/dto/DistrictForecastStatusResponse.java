package lk.agritech.connect.weather.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.weather.internal.domain.ForecastState;

/** How new the saved forecast of one district is, for administrators (ATC-094). */
public record DistrictForecastStatusResponse(int districtId,
		@Schema(nullable = true,
				description = "The last successful update. Empty when there was none.") Instant fetchedAt,
		@Schema(description = "NOT_IN_USE: no crop grows there now, so an old forecast is no problem.") ForecastState state) {

}
