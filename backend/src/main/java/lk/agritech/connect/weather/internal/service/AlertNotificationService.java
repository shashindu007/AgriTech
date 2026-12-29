package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotOwner;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.weather.internal.domain.AlertCondition;
import lk.agritech.connect.weather.internal.domain.ForecastRules;
import lk.agritech.connect.weather.internal.repository.AlertQueries;
import lk.agritech.connect.weather.internal.repository.AlertQueries.AlertRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tells farmers about their weather alerts (ATC-038): one notification per farm, risk and
 * day, however many crops it is about.
 * <p>
 * The alerts are saved before this runs, and each notification has its own transaction.
 * So one that fails takes nothing else back, and the next run tries it again.
 */
@Service
public class AlertNotificationService {

	private static final Logger log = LoggerFactory.getLogger(AlertNotificationService.class);

	private final AlertQueries alerts;

	private final CropCyclesApi crops;

	private final FarmsApi farms;

	private final NotificationsApi notifications;

	private final TransactionTemplate transaction;

	private final Clock clock;

	@Autowired
	public AlertNotificationService(AlertQueries alerts, CropCyclesApi crops, FarmsApi farms,
			NotificationsApi notifications, PlatformTransactionManager transactionManager) {
		this(alerts, crops, farms, notifications, transactionManager, Clock.systemUTC());
	}

	AlertNotificationService(AlertQueries alerts, CropCyclesApi crops, FarmsApi farms, NotificationsApi notifications,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.alerts = alerts;
		this.crops = crops;
		this.farms = farms;
		this.notifications = notifications;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/**
	 * Safe to run again: the same risk on the same day is told once per farm, also when
	 * it goes away and comes back.
	 * @throws IllegalStateException at the end, when a notification failed: the job then
	 * counts as failed and runs again
	 */
	public void sendNew() {
		LocalDate today = LocalDate.ofInstant(this.clock.instant(), ForecastRules.SRI_LANKA);
		List<AlertRow> open = this.alerts.findAllOpen(today);
		if (open.isEmpty()) {
			return;
		}
		Map<Long, ActiveCrop> active = this.crops.findAllActive()
			.stream()
			.collect(Collectors.toMap(ActiveCrop::cycleId, Function.identity()));
		Map<Long, PlotOwner> owners = this.farms
			.findPlotOwners(open.stream().map(AlertRow::plotId).distinct().toList());

		Map<Risk, List<AlertRow>> risks = new LinkedHashMap<>();
		for (AlertRow alert : open) {
			PlotOwner owner = owners.get(alert.plotId());
			// Not there: the plot was removed, or the crop was finished after the check
			if (owner != null && active.containsKey(alert.cycleId())) {
				Risk risk = new Risk(owner.farmId(), alert.condition(), alert.date());
				risks.computeIfAbsent(risk, (key) -> new ArrayList<>()).add(alert);
			}
		}

		int failed = 0;
		for (Map.Entry<Risk, List<AlertRow>> entry : risks.entrySet()) {
			Risk risk = entry.getKey();
			List<AlertRow> found = entry.getValue();
			try {
				NewNotification notification = toNotification(risk, found, owners.get(found.get(0).plotId()), active);
				this.transaction.executeWithoutResult((status) -> this.notifications.send(notification));
			}
			catch (RuntimeException ex) {
				log.warn("The weather notification for farm {} could not be sent", risk.farmId(), ex);
				failed++;
			}
		}
		if (failed > 0) {
			throw new IllegalStateException(failed + " weather notifications could not be sent");
		}
	}

	private static NewNotification toNotification(Risk risk, List<AlertRow> alerts, PlotOwner owner,
			Map<Long, ActiveCrop> active) {
		AlertRow first = alerts.get(0);
		ActiveCrop crop = active.get(first.cycleId());
		// Five beds of beans are one crop for the farmer
		long kinds = alerts.stream().map((alert) -> active.get(alert.cycleId()).cropId()).distinct().count();

		Map<String, String> params = new HashMap<>();
		params.put("date", risk.date().toString());
		params.put("farm", owner.farmName());
		params.put("moreCrops", String.valueOf(kinds - 1));
		putIfKnown(params, "riskEn", first.messageEn());
		putIfKnown(params, "riskSi", first.messageSi());
		putIfKnown(params, "riskTa", first.messageTa());
		putIfKnown(params, "cropEn", crop.crop().nameEn());
		putIfKnown(params, "cropSi", crop.crop().nameSi());
		putIfKnown(params, "cropTa", crop.crop().nameTa());

		String riskAndDay = risk.condition() + ":" + risk.date();
		return new NewNotification(owner.farmerId(), NotificationType.WEATHER_ALERT, params,
				"/weather?plotId=" + first.plotId() + "&alert=" + riskAndDay,
				"weather:" + risk.farmId() + ":" + riskAndDay);
	}

	private static void putIfKnown(Map<String, String> params, String name, String value) {
		if (value != null) {
			params.put(name, value);
		}
	}

	/**
	 * What one notification is about. The condition and not the rule: two rules for heavy
	 * rain, for example for two crops, are the same news for the farmer.
	 */
	private record Risk(long farmId, AlertCondition condition, LocalDate date) {

	}

}
