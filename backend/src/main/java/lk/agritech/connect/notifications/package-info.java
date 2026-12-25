/**
 * Notifications module.
 * <p>
 * Epic 11: notification centre, preferences, email, web-push, scheduled reminder delivery
 * (ATC-085 to ATC-089).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other
 * modules. Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(displayName = "Notifications", allowedDependencies = { "shared", "accounts", "accounts :: events" })
package lk.agritech.connect.notifications;

import org.springframework.modulith.ApplicationModule;
