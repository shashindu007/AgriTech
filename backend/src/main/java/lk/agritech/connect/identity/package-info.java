/**
 * Identity & Accounts module.
 * <p>
 * Epic 1: registration, sign-in, password reset, roles, profiles, privacy, dealer/officer verification requests (ATC-001 to ATC-009).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other modules.
 * Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(
        displayName = "Identity & Accounts",
        allowedDependencies = {"shared"}
)
package lk.agritech.connect.identity;

import org.springframework.modulith.ApplicationModule;
