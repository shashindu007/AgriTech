package lk.agritech.connect.crops.internal.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How a reminder repeats (ATC-036): every few days, at the same time of day.
 *
 * @param everyDays 1 is every day, 7 is every week
 * @param until the last day in Sri Lanka, or null for no end
 */
public record RepeatRule(int everyDays, LocalDate until) {

	public static final int MAX_DAYS = 60;

	/** The part of the iCalendar format (RFC 5545) that is used here. */
	private static final Pattern FORMAT = Pattern.compile("FREQ=DAILY;INTERVAL=([1-9]\\d?)(?:;UNTIL=(\\d{8}))?");

	public RepeatRule {
		if (everyDays < 1 || everyDays > MAX_DAYS) {
			throw new IllegalArgumentException("A reminder repeats every 1 to " + MAX_DAYS + " days, not " + everyDays);
		}
	}

	/** Reads a saved rule ({@code farm_reminders.repeat_rule}). */
	public static RepeatRule parse(String text) {
		Matcher rule = FORMAT.matcher(text);
		if (!rule.matches()) {
			throw new IllegalArgumentException("Unknown repeat rule: " + text);
		}
		String until = rule.group(2);
		return new RepeatRule(Integer.parseInt(rule.group(1)),
				(until != null) ? LocalDate.parse(until, DateTimeFormatter.BASIC_ISO_DATE) : null);
	}

	/** The rule as it is saved. */
	public String toText() {
		String rule = "FREQ=DAILY;INTERVAL=" + this.everyDays;
		return (this.until != null) ? rule + ";UNTIL=" + this.until.format(DateTimeFormatter.BASIC_ISO_DATE) : rule;
	}

	/**
	 * The next time on the schedule that is still in the future. Missed times are left
	 * out, so a farmer who was away does not get a pile of old reminders.
	 * @param due when the finished reminder was due
	 * @return empty when the last day is over
	 */
	public Optional<Instant> nextAfter(Instant due, Instant now) {
		// Sri Lanka has no summer time, so a day is always 24 hours
		Duration step = Duration.ofDays(this.everyDays);
		long missed = due.isBefore(now) ? Duration.between(due, now).dividedBy(step) : 0;
		Instant next = due.plus(step.multipliedBy(missed + 1));
		return Optional.of(next).filter((time) -> this.until == null || !ReminderRules.dayOf(time).isAfter(this.until));
	}

}
