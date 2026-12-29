package lk.agritech.connect.farms;

/**
 * Which place stands for a plot, for example for its weather (ATC-031). The plot's own
 * place comes first. Without one, the place of another plot in use on the same farm is
 * taken (the one added first), so a farmer with many small plots needs only one pin.
 *
 * @param plotId the plot asked for
 * @param plotName the name of that plot
 * @param districtId the district of the farm
 * @param location the place, private like every {@link PlotLocation}; null when no plot
 * of the farm has one
 * @param locationPlotId the plot this place belongs to, or null
 * @param locationPlotName the name of that plot, or null
 */
public record PlotPlace(long plotId, String plotName, short districtId, PlotLocation location, Long locationPlotId,
		String locationPlotName) {

	/** Whether the place is the plot's own, and not taken from another plot. */
	public boolean ownLocation() {
		return this.locationPlotId != null && this.locationPlotId == this.plotId;
	}

}
