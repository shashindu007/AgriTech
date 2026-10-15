/**
 * Administration module.
 * <p>
 * Epic 12: verification queues, report handling, moderation, data import status,
 * announcements, platform statistics. Sits on top of the other modules; no module may
 * depend on admin (ATC-090 to ATC-096).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other
 * modules. Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(displayName = "Administration")
package lk.agritech.connect.admin;

import org.springframework.modulith.ApplicationModule;
