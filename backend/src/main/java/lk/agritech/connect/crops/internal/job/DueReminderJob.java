package lk.agritech.connect.crops.internal.job;

import lk.agritech.connect.crops.internal.service.DueReminderService;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;

import org.springframework.stereotype.Component;

/**
 * Tells farmers every 15 minutes about work that is due (ATC-085, ATC-089). Times are
 * saved in UTC; the plan of this job is in Sri Lanka time.
 * <p>
 * JobRunr saves the class and method name with each job. When you rename them, keep the
 * job ID, so the old plan is replaced.
 */
@Component
public class DueReminderJob {

	public static final String ID = "due-reminders";

	private final DueReminderService service;

	DueReminderJob(DueReminderService service) {
		this.service = service;
	}

	/**
	 * Two retries only: the next run is never more than 15 minutes away. A retry sends
	 * only what was not sent before.
	 */
	@Recurring(id = ID, cron = "*/15 * * * *", zoneId = "Asia/Colombo")
	@Job(name = "Tell farmers about due work", retries = 2)
	public void run() {
		this.service.sendDue();
	}

}
