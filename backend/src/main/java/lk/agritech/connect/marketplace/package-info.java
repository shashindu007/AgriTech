/**
 * Produce Marketplace module.
 * <p>
 * Epics 8 and 9: produce listings, search, filters, quantity lock, reports, offers,
 * acceptance, expiry, orders, cancellation, offer/order audit (ATC-054 to ATC-076).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other
 * modules. Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(displayName = "Produce Marketplace",
		allowedDependencies = { "shared", "accounts", "accounts :: events", "farms", "crops", "notifications" })
package lk.agritech.connect.marketplace;

import org.springframework.modulith.ApplicationModule;
