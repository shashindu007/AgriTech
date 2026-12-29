package lk.agritech.connect.weather.internal.job;

import lk.agritech.connect.weather.internal.service.AlertCheckService;
import lk.agritech.connect.weather.internal.service.AlertNotificationService;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;

import org.springframework.stereotype.Component;

/**
 * Checks the weather alerts every hour (ATC-034) and tells the farmers about new ones
 * (ATC-038). A forecast is reused for 3 hours, so most runs ask Open-Meteo nothing.
 * <p>
 * JobRunr saves the class and method name with each job. When you rename them, keep the
 * job ID, so the old plan is replaced.
 */
@Component
public class WeatherAlertJob {

	public static final String ID = "weather-alerts";

	private final AlertCheckService service;

	private final AlertNotificationService notifications;

	WeatherAlertJob(AlertCheckService service, AlertNotificationService notifications) {
		this.service = service;
		this.notifications = notifications;
	}

	/** Two retries only: the next run is never more than an hour away. */
	@Recurring(id = ID, cron = "0 * * * *", zoneId = "Asia/Colombo")
	@Job(name = "Check weather alerts", retries = 2)
	public void run() {
		try {
			this.service.checkAll();
		}
		finally {
			// One place that failed must not hold back the messages of the others
			this.notifications.sendNew();
		}
	}

}
