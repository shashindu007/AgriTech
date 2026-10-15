/**
 * Farm Finance module.
 * <p>
 * Epic 4: expense totals, income, income-minus-costs estimate, expected vs actual, printable summary; sale-to-income listener (ATC-026 to ATC-030, ATC-072).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other modules.
 * Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(
        displayName = "Farm Finance",
        allowedDependencies = {"shared", "identity", "farm", "crop", "marketplace :: events"}
)
package lk.agritech.connect.finance;

import org.springframework.modulith.ApplicationModule;
