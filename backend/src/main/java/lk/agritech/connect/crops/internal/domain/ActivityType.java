package lk.agritech.connect.crops.internal.domain;

/**
 * A kind of farm work (ER diagram, {@code farm_activities.activity_type}, ATC-018).
 * Fertilizer use is a {@code FERTILIZING} activity with an input usage (ATC-019).
 */
public enum ActivityType {

	WATERING, WEEDING, PRUNING, SPRAYING, FERTILIZING, PEST_OBSERVATION, OTHER

}
