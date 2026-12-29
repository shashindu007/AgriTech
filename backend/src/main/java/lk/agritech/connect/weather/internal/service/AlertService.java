package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.repository.AlertQueries.AlertRow;
import lk.agritech.connect.weather.internal.web.dto.WeatherAlertResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The weather alerts a farmer sees (ATC-034). An alert belongs to the farmer of its plot,
 * so every method asks {@link FarmsApi} for the farmer's plots first.
 */
@Service
public class AlertService {

	private final AlertQueries alerts;

	private final CropCyclesApi crops;

	private final FarmsApi farms;

	private final Clock clock = Clock.systemUTC();

	AlertService(AlertQueries alerts, CropCyclesApi crops, FarmsApi farms) {
		this.alerts = alerts;
		this.crops = crops;
		this.farms = farms;
	}

	/**
	 * My alerts from today on, the earliest day first. Crops in one square of about 1 km
	 * with the same risk on the same day are one entry, so a farmer does not read the
	 * same text again and again.
	 */
	@Transactional(readOnly = true)
	public List<WeatherAlertResponse> list(long ownerId) {
		Map<Long, PlotSummary> plots = this.farms.findOwnedPlots(ownerId)
			.stream()
			.collect(Collectors.toMap(PlotSummary::id, Function.identity()));
		Map<Long, ActiveCrop> active = this.crops.findActiveOnPlots(plots.keySet())
			.stream()
			.collect(Collectors.toMap(ActiveCrop::cycleId, Function.identity()));
		Map<Long, PlotPlace> places = this.farms.findPlotPlaces(plots.keySet());
		LocalDate today = LocalDate.ofInstant(this.clock.instant(), ForecastRules.SRI_LANKA);

		Map<Group, List<AlertRow>> groups = new LinkedHashMap<>();
		for (AlertRow alert : this.alerts.findOpen(plots.keySet(), today)) {
			// A crop that was finished after the last check needs no alert any more
			if (active.containsKey(alert.cycleId())) {
				Group group = Group.of(alert, places.get(alert.plotId()));
				groups.computeIfAbsent(group, (key) -> new ArrayList<>()).add(alert);
			}
		}
		return groups.values()
			.stream()
			.map((group) -> WeatherAlertResponse.of(places.get(group.get(0).plotId()), group, active, plots))
			.toList();
	}

	/**
	 * Hides alerts for good, also when the forecast changes later.
	 * @throws NotFoundException when one of them is not this farmer's: then none is
	 * hidden
	 */
	@Transactional
	public void dismiss(Set<Long> alertIds, long ownerId) {
		List<Long> plotIds = this.farms.findOwnedPlots(ownerId).stream().map(PlotSummary::id).toList();
		if (this.alerts.dismiss(alertIds, plotIds) != alertIds.size()) {
			throw new NotFoundException("Weather alert");
		}
	}

	/**
	 * @param townOf the district when the forecast is only the one of its main town, else
	 * null: the text for the farmer is different, also in the same square
	 */
	private record Group(LocalDate date, int ruleId, String gridKey, Short townOf) {

		static Group of(AlertRow alert, PlotPlace place) {
			return new Group(alert.date(), alert.ruleId(), ForecastService.pointOf(place).gridKey(),
					(place.location() == null) ? place.districtId() : null);
		}

	}

}
