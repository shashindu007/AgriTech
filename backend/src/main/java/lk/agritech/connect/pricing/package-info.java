/**
 * Reference Prices module.
 * <p>
 * Epic 7: reference prices, filters, trends, update labels, admin upload, target-price alerts, HARTI import (ATC-047 to ATC-053).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other modules.
 * Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(
        displayName = "Reference Prices",
        allowedDependencies = {"shared", "identity", "notification"}
)
package lk.agritech.connect.pricing;

import org.springframework.modulith.ApplicationModule;
