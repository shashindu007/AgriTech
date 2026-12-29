/**
 * Farming Guidance module.
 * <p>
 * Epic 6: guidance library, sources and dates, review and publish, tags, officer drafts,
 * languages (ATC-039 to ATC-046, ATC-116).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other
 * modules. Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(displayName = "Farming Guidance", allowedDependencies = { "shared", "accounts", "notifications" })
package lk.agritech.connect.guidance;

import org.springframework.modulith.ApplicationModule;
