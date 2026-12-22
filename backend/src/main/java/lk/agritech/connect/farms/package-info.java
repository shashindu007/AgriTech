/**
 * Farm & Land module.
 * <p>
 * Epic 2: farms, plots, location, area calculation, units, soil/irrigation, plot change
 * history (ATC-010 to ATC-015).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other
 * modules. Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 *
 * <h2>Using farms from another module</h2> Inject
 * {@link lk.agritech.connect.farms.FarmsApi} and ask with the signed-in user's ID, for
 * example to check that a plot belongs to the user before saving a crop cycle on it
 * (ATC-016):
 *
 * <pre>
 * PlotSummary plot = farmsApi.findOwnedPlot(request.plotId(), userId)
 *     .orElseThrow(() -&gt; new NotFoundException("Plot"));
 * </pre>
 *
 * Keep only the plot ID in your own table (a foreign key to {@code plots.id} is fine);
 * never read or join the farms or plots tables. A plot of another farmer and an archived
 * plot are both "not found".
 * <p>
 * REST API for the website: {@code /api/farms/farms}, {@code /api/farms/plots} and
 * {@code /api/farms/form-options}, farmers only.
 */
@ApplicationModule(displayName = "Farm & Land", allowedDependencies = { "shared", "accounts" })
package lk.agritech.connect.farms;

import org.springframework.modulith.ApplicationModule;
