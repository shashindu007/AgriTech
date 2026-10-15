/**
 * Farm & Land module.
 * <p>
 * Epic 2: farms, plots, location, area calculation, units, soil/irrigation, plot change history (ATC-010 to ATC-015).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other modules.
 * Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(
        displayName = "Farm & Land",
        allowedDependencies = {"shared", "identity"}
)
package lk.agritech.connect.farm;

import org.springframework.modulith.ApplicationModule;
