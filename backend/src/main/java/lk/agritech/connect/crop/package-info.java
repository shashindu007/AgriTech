/**
 * Crop Cycles module.
 * <p>
 * Epic 3: crop cycles, stages, activities, fertilizer, expenses, harvest, notes/photos, calendar, task reminders (ATC-016 to ATC-025, ATC-036).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other modules.
 * Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(
        displayName = "Crop Cycles",
        allowedDependencies = {"shared", "identity", "farm", "notification"}
)
package lk.agritech.connect.crop;

import org.springframework.modulith.ApplicationModule;
