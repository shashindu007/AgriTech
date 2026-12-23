package lk.agritech.connect.crops.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

/** Checks shared by the records of a crop cycle (ATC-018 to ATC-022). */
final class RecordChecks {

	static final String BAD_QUANTITY = "Enter a number above 0, with up to 3 decimals.";

	static final String BAD_MONEY = "Enter an amount in Rs above 0, with up to 2 decimals.";

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private RecordChecks() {
	}

	static LocalDate today() {
		return LocalDate.now(SRI_LANKA);
	}

	/** A record is about something that happened, so today in Sri Lanka or earlier. */
	static void checkDate(String field, LocalDate date, List<InvalidField> errors) {
		if (date.isAfter(today())) {
			errors.add(new InvalidField(field, "The date cannot be in the future. Choose today or earlier."));
		}
	}

	static void throwIfAny(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

}
