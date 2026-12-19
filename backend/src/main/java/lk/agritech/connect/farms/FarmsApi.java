package lk.agritech.connect.farms;

import java.util.List;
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
 * Every method answers only for the given owner, so a plot of another farmer is "not
 * found" (404), never "forbidden". Archived plots are never returned.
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

}
