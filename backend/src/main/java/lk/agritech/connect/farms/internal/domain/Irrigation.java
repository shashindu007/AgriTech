package lk.agritech.connect.farms.internal.domain;

/** How a plot gets its water (ATC-014). */
public enum Irrigation {

	/** Only the rain, no irrigation. */
	RAIN_FED,

	/** The field is flooded from a channel, as for paddy. */
	FLOOD,

	SPRINKLER,

	DRIP,

	/** With a hose, a can or a bucket. */
	BY_HAND,

	OTHER

}
