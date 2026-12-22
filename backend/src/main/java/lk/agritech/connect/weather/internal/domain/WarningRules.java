package lk.agritech.connect.weather.internal.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;

/**
 * When an official warning is shown, and which times are accepted (ATC-035).
 */
public final class WarningRules {

	/** The only supported official source. */
	public static final String SOURCE = "DEPT_OF_METEOROLOGY";

	private WarningRules() {
	}

	/** Shown from the moment it was issued until just before its end. */
	public static boolean isActive(Instant issuedAt, Instant validUntil, Instant now) {
		return !issuedAt.isAfter(now) && now.isBefore(validUntil);
	}

	/** What is wrong with the times of a new or corrected warning. Empty when fine. */
	public static List<InvalidField> checkTimes(WarningContent content, Instant now) {
		List<InvalidField> invalid = new ArrayList<>();
		if (content.issuedAt().isAfter(now)) {
			invalid.add(new InvalidField("issuedAt", "The issue time cannot be in the future."));
		}
		if (!content.validUntil().isAfter(content.issuedAt())) {
			invalid.add(new InvalidField("validUntil", "The end time must be after the issue time."));
		}
		else if (!content.validUntil().isAfter(now)) {
			invalid.add(new InvalidField("validUntil", "The end time must be in the future."));
		}
		return invalid;
	}

}
