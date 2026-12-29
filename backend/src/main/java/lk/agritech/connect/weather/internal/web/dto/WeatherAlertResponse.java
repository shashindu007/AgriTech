package lk.agritech.connect.weather.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import lk.agritech.connect.weather.internal.domain.AlertCondition;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.repository.AlertQueries.AlertRow;

/**
 * One risk on one day for the crops of one place (ATC-034, ATC-031).
 */
@Schema(description = "A possible weather risk on one day, for my crops in one place. Our own rule on a forecast: "
		+ "a risk, not a certainty, and not an official warning.")
public record WeatherAlertResponse(@Schema(description = "Send all of them to hide this entry.") List<Long> alertIds,
		LocalDate forecastDate, AlertCondition condition, String messageEn, String messageSi,
		@Schema(nullable = true, description = "Empty until it is translated.") String messageTa,
		@Schema(description = "The value in the forecast: mm of rain, °C or km/h.") BigDecimal forecastValue,
		@Schema(description = "The district of the plots.") int districtId, ForecastPlace place,
		@Schema(description = "Where the forecast comes from.", example = "OPEN_METEO") String source,
		@Schema(description = "When we got the forecast from the source.") Instant fetchedAt,
		List<AffectedCrop> crops) {

	/** Alerts with the same day, rule and place as one entry. */
	public static WeatherAlertResponse of(PlotPlace place, List<AlertRow> alerts, Map<Long, ActiveCrop> crops,
			Map<Long, PlotSummary> plots) {
		AlertRow first = alerts.get(0);
		return new WeatherAlertResponse(alerts.stream().map(AlertRow::id).toList(), first.date(), first.condition(),
				first.messageEn(), first.messageSi(), first.messageTa(), first.value(), place.districtId(),
				ForecastPlace.of(place), ForecastRules.SOURCE, first.fetchedAt(),
				alerts.stream()
					.map((alert) -> new AffectedCrop(alert.cycleId(), crops.get(alert.cycleId()).crop(),
							plots.get(alert.plotId()).name()))
					.toList());
	}

	/** A crop that may be affected. */
	public record AffectedCrop(long cropCycleId, TranslatedNames crop, String plotName) {

	}

}
