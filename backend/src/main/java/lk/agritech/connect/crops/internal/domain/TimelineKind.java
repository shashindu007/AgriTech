package lk.agritech.connect.crops.internal.domain;

/**
 * What an entry of the farm calendar is about (ATC-024). On one day, entries without a
 * time are shown in this order.
 */
public enum TimelineKind {

	/** The planting date of the plan. */
	PLANTING_DATE,

	/** The crop moved to another stage. */
	STAGE_CHANGE,

	/** Farm work that was done. */
	ACTIVITY,

	/** An actual harvest. */
	HARVEST,

	/** Money spent. */
	EXPENSE,

	/** The harvest date of the plan. Expected, not actual. */
	EXPECTED_HARVEST,

	/** Planned work, open or done. */
	REMINDER

}
