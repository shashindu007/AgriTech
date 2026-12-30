package lk.agritech.connect.notifications.internal.job;

import lk.agritech.connect.notifications.internal.service.EmailDeliveryService;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;

import org.springframework.stereotype.Component;

/**
 * Sends the notification emails that are due, every minute (ATC-087).
 * <p>
 * JobRunr saves the class and method name with each job. When you rename them, keep the
 * job ID, so the old plan is replaced.
 */
@Component
public class EmailDeliveryJob {

	public static final String ID = "notification-emails";

	private final EmailDeliveryService service;

	EmailDeliveryJob(EmailDeliveryService service) {
		this.service = service;
	}

	/**
	 * No retries of the job: the next run is a minute away, and each email has its own.
	 */
	@Recurring(id = ID, cron = "* * * * *", zoneId = "Asia/Colombo")
	@Job(name = "Send notification emails", retries = 0)
	public void run() {
		this.service.sendDue();
	}

}
