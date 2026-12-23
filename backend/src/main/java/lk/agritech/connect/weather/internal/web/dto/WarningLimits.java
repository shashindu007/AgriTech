package lk.agritech.connect.weather.internal.web.dto;

/** Limits and messages shared by the warning request records (ATC-035). */
final class WarningLimits {

	static final int TITLE_MAX = 200;

	static final int MESSAGE_MAX = 4000;

	static final int LINK_MAX = 500;

	static final int REASON_MAX = 500;

	/** There are 25 districts. */
	static final int DISTRICTS_MAX = 25;

	/** Empty (no link), or a web link: the same rule as the database check. */
	static final String WEB_LINK = "^\\s*$|^\\s*https?://\\S+\\s*$";

	static final String TITLE_TOO_LONG = "Keep the title to 200 characters or fewer.";

	static final String MESSAGE_TOO_LONG = "Keep the message to 4000 characters or fewer.";

	static final String CHOOSE_DISTRICT = "Choose districts from the list.";

	private WarningLimits() {
	}

}
