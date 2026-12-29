package lk.agritech.connect.weather.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.weather.WeatherApi;
import lk.agritech.connect.weather.internal.repository.AlertQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The answers the weather module gives other modules ({@link WeatherApi}). */
@Service
class WeatherApiService implements WeatherApi {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final AlertQueries alerts;

	private final CropCyclesApi crops;

	private final FarmsApi farms;

	WeatherApiService(AlertQueries alerts, CropCyclesApi crops, FarmsApi farms) {
		this.alerts = alerts;
		this.crops = crops;
		this.farms = farms;
	}

	@Override
	@Transactional(readOnly = true)
	public long countOpenAlerts() {
		// The same crops as on the farmer's alert page: still growing, on a plot that is
		// in use
		List<ActiveCrop> growing = this.crops.findAllActive();
		Set<Long> plotsInUse = this.farms
			.findPlotDistricts(growing.stream().map(ActiveCrop::plotId).distinct().toList())
			.keySet();
		List<Long> cycleIds = growing.stream()
			.filter((crop) -> plotsInUse.contains(crop.plotId()))
			.map(ActiveCrop::cycleId)
			.toList();
		return this.alerts.countOpen(cycleIds, LocalDate.now(SRI_LANKA));
	}

}
