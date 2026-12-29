package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.weather.internal.domain.AlertRule;
import lk.agritech.connect.weather.internal.domain.AlertRules;
import lk.agritech.connect.weather.internal.domain.ForecastDay;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.domain.WeatherPoint;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.repository.AlertQueries.Finding;
import lk.agritech.connect.weather.internal.repository.AlertQueries.Findings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Compares the forecast with every active crop and saves the risks (ATC-034). Safe to run
 * again at any time: a second run updates the same alerts.
 * <p>
 * The forecast is for the place of the plot (ATC-031). It is asked for once per square of
 * about 1 km, not once per crop, so many small plots side by side cost one call.
 * <p>
 * Not {@code @Transactional} on purpose: no database connection is held while we wait for
 * Open-Meteo. Each square is saved in its own transaction.
 */
@Service
public class AlertCheckService {

	private static final Logger log = LoggerFactory.getLogger(AlertCheckService.class);

	/**
	 * So many squares in a row without a new forecast mean that Open-Meteo is down. Each
	 * try can take 8 seconds, so the job does not go on for hours.
	 */
	static final int STOP_AFTER = 5;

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
	 * Checks every square with an active crop. One that fails does not stop the others.
	 * @throws IllegalStateException at the end, when a square failed: the job then counts
	 * as failed and runs again
	 */
	public void checkAll() {
		List<AlertRule> rules = this.alerts.findActiveRules();
		if (rules.isEmpty()) {
			return;
		}
		List<Square> squares = squaresInUse();
		// Another order each time. Else, after an early stop, the last ones may never get
		// their turn
		Collections.shuffle(squares);
		List<String> failed = new ArrayList<>();
		int withoutForecast = 0;
		for (Square square : squares) {
			try {
				withoutForecast = check(square, rules) ? 0 : withoutForecast + 1;
			}
			catch (RuntimeException ex) {
				log.warn("Weather alerts of square {} could not be checked", square.gridKey(), ex);
				failed.add(square.gridKey());
			}
			if (withoutForecast == STOP_AFTER) {
				log.warn("No new forecast for {} squares in a row, so the check stops until the next run", STOP_AFTER);
				break;
			}
		}
		if (!failed.isEmpty()) {
			throw new IllegalStateException("Weather alerts could not be checked for squares " + failed);
		}
	}

	/**
	 * The squares the job keeps a forecast for, by district: a crop grows there now
	 * (ATC-094).
	 * @return grid keys by district ID
	 */
	public Map<Short, Set<String>> squaresByDistrict() {
		Map<Short, Set<String>> byDistrict = new HashMap<>();
		for (Square square : squaresInUse()) {
			for (Short districtId : square.districtIds()) {
				byDistrict.computeIfAbsent(districtId, (id) -> new HashSet<>()).add(square.gridKey());
			}
		}
		return byDistrict;
	}

	private List<Square> squaresInUse() {
		List<ActiveCrop> active = this.crops.findAllActive();
		Map<Long, PlotPlace> places = this.farms
			.findPlotPlaces(active.stream().map(ActiveCrop::plotId).distinct().toList());
		Map<String, Square> squares = new HashMap<>();
		for (ActiveCrop crop : active) {
			// No place: the plot is archived
			PlotPlace place = places.get(crop.plotId());
			if (place != null) {
				WeatherPoint point = ForecastService.pointOf(place);
				Square square = squares.computeIfAbsent(point.gridKey(),
						(key) -> new Square(key, point, new HashSet<>(), new ArrayList<>()));
				square.districtIds().add(place.districtId());
				square.crops().add(crop);
			}
		}
		return new ArrayList<>(squares.values());
	}

	// False when there is no new forecast for this square
	private boolean check(Square square, List<AlertRule> rules) {
		ForecastService.Found found;
		try {
			found = this.forecasts.forPoint(square.point());
		}
		catch (ApiException ex) {
			// Open-Meteo is down and nothing is saved. The next run tries again.
			log.info("No forecast for square {}, so its weather alerts stay as they are", square.gridKey());
			return false;
		}
		if (found.stale()) {
			// An old forecast must not raise an alert, and must not take one back
			log.info("Only an old forecast for square {}, so its weather alerts stay as they are", square.gridKey());
			return false;
		}
		LocalDate today = LocalDate.ofInstant(this.clock.instant(), ForecastRules.SRI_LANKA);
		List<ForecastDay> days = AlertRules.daysToCheck(found.forecast().days(), today);
		this.alerts.save(found.forecast().fetchedAt(), compare(rules, square.crops(), days, today));
		return true;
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

	/**
	 * A forecast square with its crops.
	 *
	 * @param point one of the places in it, already rounded
	 */
	private record Square(String gridKey, WeatherPoint point, Set<Short> districtIds, List<ActiveCrop> crops) {

	}

}
