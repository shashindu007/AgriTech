package lk.agritech.connect.guidance.internal.web.dto;

/** Limits and messages shared by the announcement requests (ATC-095). */
final class AnnouncementLimits {

	static final int TITLE_MAX = 200;

	static final int TEXT_MAX = 4000;

	static final int REASON_MAX = 500;

	/** There are 25 districts. */
	static final int DISTRICTS_MAX = 25;

	static final String TITLE_TOO_LONG = "Keep the title to 200 characters or fewer.";

	static final String TEXT_TOO_LONG = "Keep the text to 4000 characters or fewer.";

	static final String REASON_TOO_LONG = "Keep the reason to 500 characters or fewer.";

	static final String CHOOSE_DISTRICT = "Choose districts from the list.";

	/** PostgreSQL cannot save this character. */
	static final String NO_NUL = "[^\\x00]*";

	static final String BAD_TEXT = "Remove special control characters from the text.";

	private AnnouncementLimits() {
	}

}
