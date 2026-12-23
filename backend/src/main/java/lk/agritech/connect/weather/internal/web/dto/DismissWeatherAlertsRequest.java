package lk.agritech.connect.weather.internal.web.dto;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The alerts a farmer does not want to see any more (ATC-034). */
public record DismissWeatherAlertsRequest(
		@Schema(description = "The alertIds of the entry.") @NotEmpty(message = "Choose an alert.") @Size(max = 500,
				message = "Choose 500 alerts or fewer.") Set<@NotNull(message = "Choose an alert.") Long> alertIds) {

}
