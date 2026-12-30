package lk.agritech.connect.notifications.internal.job;

import lk.agritech.connect.notifications.internal.service.PushDeliveryService;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;

import org.springframework.stereotype.Component;

/**
 * Sends the push messages that are due, every minute (ATC-088).
 * <p>
 * JobRunr saves the class and method name with each job. When you rename them, keep the
 * job ID, so the old plan is replaced.
 */
@Component
public class PushDeliveryJob {

	public static final String ID = "notification-push-messages";

	private final PushDeliveryService service;

	PushDeliveryJob(PushDeliveryService service) {
		this.service = service;
	}

	/**
	 * No retries of the job: the next run is a minute away, and each message has its own.
	 */
	@Recurring(id = ID, cron = "* * * * *", zoneId = "Asia/Colombo")
	@Job(name = "Send push messages", retries = 0)
	public void run() {
		this.service.sendDue();
	}

}
