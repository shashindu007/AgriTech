package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.weather.internal.domain.AlertRule;
import lk.agritech.connect.weather.internal.domain.AlertRules;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.repository.AlertQueries.Finding;
import lk.agritech.connect.weather.internal.repository.AlertQueries.Findings;
import lk.agritech.connect.weather.internal.web.dto.ForecastResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Compares the forecast with every active crop and saves the risks (ATC-034). Safe to run
 * again at any time: a second run updates the same alerts.
 * <p>
 * The forecast is the one of the district's main town, until plots have a location
 * (ATC-031). It is asked for once per district, not once per crop.
 * <p>
 * Not {@code @Transactional} on purpose: no database connection is held while we wait for
 * Open-Meteo. Each district is saved in its own transaction.
 */
@Service
public class AlertCheckService {

	private static final Logger log = LoggerFactory.getLogger(AlertCheckService.class);

	private final CropCyclesApi crops;

	private final FarmsApi farms;

	private final ForecastService forecasts;

	private final AlertQueries alerts;

	private final Clock clock;

	@Autowired
	public AlertCheckService(CropCyclesApi crops, FarmsApi farms, ForecastService forecasts, AlertQueries alerts) {
		this(crops, farms, forecasts, alerts, Clock.systemUTC());
	}

	AlertCheckService(CropCyclesApi crops, FarmsApi farms, ForecastService forecasts, AlertQueries alerts,
			Clock clock) {
		this.crops = crops;
		this.farms = farms;
		this.forecasts = forecasts;
		this.alerts = alerts;
		this.clock = clock;
	}

	/**
	 * Checks every district with an active crop. One district that fails does not stop
	 * the others.
	 * @throws IllegalStateException at the end, when a district failed: the job then
	 * counts as failed and runs again
	 */
	public void checkAll() {
		List<AlertRule> rules = this.alerts.findActiveRules();
		if (rules.isEmpty()) {
			return;
		}
		Map<Short, List<ActiveCrop>> cropsByDistrict = cropsByDistrict();
		List<Short> failed = new ArrayList<>();
		cropsByDistrict.forEach((districtId, districtCrops) -> {
			try {
				checkDistrict(districtId, districtCrops, rules);
			}
			catch (RuntimeException ex) {
				log.warn("Weather alerts of district {} could not be checked", districtId, ex);
				failed.add(districtId);
			}
		});
		if (!failed.isEmpty()) {
			throw new IllegalStateException("Weather alerts could not be checked for districts " + failed);
		}
	}

	/** The districts the job keeps a forecast for: a crop grows there now (ATC-094). */
	public Set<Short> districtsInUse() {
		return cropsByDistrict().keySet();
	}

	private Map<Short, List<ActiveCrop>> cropsByDistrict() {
		List<ActiveCrop> active = this.crops.findAllActive();
		Map<Long, Short> districts = this.farms
			.findPlotDistricts(active.stream().map(ActiveCrop::plotId).distinct().toList());
		Map<Short, List<ActiveCrop>> byDistrict = new TreeMap<>();
		for (ActiveCrop crop : active) {
			// No district: the plot is archived
			Short districtId = districts.get(crop.plotId());
			if (districtId != null) {
				byDistrict.computeIfAbsent(districtId, (id) -> new ArrayList<>()).add(crop);
			}
		}
		return byDistrict;
	}

	private void checkDistrict(short districtId, List<ActiveCrop> districtCrops, List<AlertRule> rules) {
		ForecastResponse forecast;
		try {
			forecast = this.forecasts.forDistrict(districtId);
		}
		catch (ApiException ex) {
			// Open-Meteo is down and nothing is saved. The next run tries again.
			log.info("No forecast for district {}, so its weather alerts stay as they are", districtId);
			return;
		}
		if (forecast.stale()) {
			// An old forecast must not raise an alert, and must not take one back
			log.info("Only an old forecast for district {}, so its weather alerts stay as they are", districtId);
			return;
		}
		LocalDate today = LocalDate.ofInstant(this.clock.instant(), ForecastRules.SRI_LANKA);
		List<ForecastDay> days = AlertRules
			.daysToCheck(forecast.days().stream().map(ForecastResponse.Day::toForecastDay).toList(), today);
		this.alerts.save(forecast.fetchedAt(), compare(rules, districtCrops, days, today));
	}

	private static Findings compare(List<AlertRule> rules, List<ActiveCrop> crops, List<ForecastDay> days,
			LocalDate today) {
		Findings findings = new Findings(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		for (AlertRule rule : rules) {
			List<ActiveCrop> fitting = crops.stream()
				.filter((crop) -> AlertRules.fits(rule, crop.cropId(), crop.stage()))
				.toList();
			List<ActiveCrop> others = crops.stream().filter((crop) -> !fitting.contains(crop)).toList();
			if (!others.isEmpty()) {
				findings.noLongerFits().add(new Finding(rule.id(), today, null, others));
			}
			if (fitting.isEmpty()) {
				continue;
			}
			for (ForecastDay day : days) {
				Finding finding = new Finding(rule.id(), day.date(), rule.condition().valueOn(day), fitting);
				switch (AlertRules.check(rule, day)) {
					case YES -> findings.raised().add(finding);
					case NO -> findings.over().add(finding);
					case UNKNOWN -> {
						// No value is not "no risk": an alert we have stays as it is
					}
				}
			}
		}
		return findings;
	}

}
