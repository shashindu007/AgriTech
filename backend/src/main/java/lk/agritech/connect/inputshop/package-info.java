/**
 * Input Marketplace module.
 * <p>
 * Epic 10: agro-dealer profiles, product listings, stock/price, input search, orders and
 * enquiries, admin review (ATC-077 to ATC-084).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other
 * modules. Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(displayName = "Input Marketplace",
		allowedDependencies = { "shared", "accounts", "crops", "notifications" })
package lk.agritech.connect.inputshop;

import org.springframework.modulith.ApplicationModule;
