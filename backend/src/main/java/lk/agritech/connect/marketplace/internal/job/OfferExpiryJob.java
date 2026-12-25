package lk.agritech.connect.marketplace.internal.job;

import lk.agritech.connect.marketplace.internal.service.OfferExpiryService;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;

import org.springframework.stereotype.Component;

/**
 * Closes the offers whose time is over, and tells who has an offer that ends today
 * (ATC-067).
 * <p>
 * JobRunr saves the class and method names with each job. When you rename them, keep the
 * job IDs, so the old plans are replaced.
 */
@Component
public class OfferExpiryJob {

	private final OfferExpiryService service;

	OfferExpiryJob(OfferExpiryService service) {
		this.service = service;
	}

	/**
	 * Offers end one second before midnight, so the run at midnight closes them at once.
	 * The other runs are there for when the server was off at midnight.
	 */
	@Recurring(id = "offers-expire", cron = "0 * * * *", zoneId = "Asia/Colombo")
	@Job(name = "Close offers whose time is over", retries = 2)
	public void expire() {
		this.service.expireOver();
	}

	/**
	 * Every offer ends at the end of a day, so one run in the morning tells about each
	 * offer once.
	 */
	@Recurring(id = "offers-ending-today", cron = "0 8 * * *", zoneId = "Asia/Colombo")
	@Job(name = "Tell about offers that end today", retries = 2)
	public void tellEndingToday() {
		this.service.tellEndingToday();
	}

}
