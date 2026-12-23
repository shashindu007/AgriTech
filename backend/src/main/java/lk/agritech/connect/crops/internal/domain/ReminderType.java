package lk.agritech.connect.crops.internal.domain;

/** The planned work a farmer can be reminded of (ATC-036). */
public enum ReminderType {

	PLANTING, WATERING, FERTILIZER, HARVEST,

	/** Anything else, such as weeding. It needs a title. */
	OTHER

}
