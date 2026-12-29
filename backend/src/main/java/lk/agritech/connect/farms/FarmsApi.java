package lk.agritech.connect.farms;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What other modules may ask the farms module (ATC-010). Use it instead of reading the
 * farms or plots tables, for example in crops (ATC-016):
 *
 * <pre>
 * PlotSummary plot = farmsApi.findOwnedPlot(plotId, userId)
 *     .orElseThrow(() -&gt; new NotFoundException("Plot"));
 * </pre>
 *
 * Every method with an owner answers only for this owner, so a plot of another farmer is
 * "not found" (404), never "forbidden". Archived plots are never returned, except by
 * {@link #findOwnedPlotsWithRemoved}.
 */
public interface FarmsApi {

	/**
	 * @param plotId the plot asked for
	 * @param ownerId the signed-in user ({@code sub} of the access token)
	 * @return the plot when it exists, is in use and belongs to this user
	 */
	Optional<PlotSummary> findOwnedPlot(long plotId, long ownerId);

	/** All plots in use of this user, on all their farms, by farm then plot name. */
	List<PlotSummary> findOwnedPlots(long ownerId);

	/**
	 * All plots of this user, also the ones they removed (ATC-025). Only to show old
	 * records: nothing new may be saved for a removed plot.
	 */
	List<OwnedPlot> findOwnedPlotsWithRemoved(long ownerId);

	/**
	 * The district of each of these plots (ATC-034). An archived plot is left out. Only
	 * for background jobs: this does not check who owns the plots.
	 * @return district ID by plot ID
	 */
	Map<Long, Short> findPlotDistricts(Collection<Long> plotIds);

	/**
	 * The exact place of each of these plots (ATC-011), for work on the server such as
	 * the weather of a plot (ATC-031). An archived plot, or one without a place, is left
	 * out.
	 * <p>
	 * This does not check who owns the plots. The place is private: it may go back only
	 * to the owner, never to another user. Show others the district instead.
	 * @return location by plot ID
	 */
	Map<Long, PlotLocation> findPlotLocations(Collection<Long> plotIds);

	/**
	 * The place that stands for each of these plots: its own, or that of another plot on
	 * the same farm (ATC-031). An archived plot is left out, and its place is not used.
	 * <p>
	 * This does not check who owns the plots, and the place is private, as in
	 * {@link #findPlotLocations}.
	 * @return place by plot ID
	 */
	Map<Long, PlotPlace> findPlotPlaces(Collection<Long> plotIds);

	/**
	 * The farm and the farmer of each of these plots (ATC-038). An archived plot is left
	 * out. Only for background jobs that tell the farmer something: never send who a
	 * farmer is to another user.
	 * @return owner by plot ID
	 */
	Map<Long, PlotOwner> findPlotOwners(Collection<Long> plotIds);

}
