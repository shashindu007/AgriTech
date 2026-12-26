package lk.agritech.connect.farms.internal.domain;

/** Where the water of a plot comes from (ATC-014). */
public enum WaterSource {

	RAIN,

	/** A village tank or a reservoir (wewa). */
	TANK,

	CANAL,

	RIVER,

	/** A dug well. */
	WELL,

	/** A tube well or an agro-well with a pump. */
	TUBE_WELL,

	/** Pipe-borne water. */
	PIPE,

	OTHER

}
