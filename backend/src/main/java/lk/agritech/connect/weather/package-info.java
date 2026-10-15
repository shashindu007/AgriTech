/**
 * Weather & Alerts module.
 * <p>
 * Epic 5: forecast by location (Open-Meteo), source/time, rule-based alerts, official warnings, weather beside task (ATC-031 to ATC-035, ATC-037, ATC-038).
 * <p>
 * Public API: types placed directly in this package (services, DTOs) can be used by other modules.
 * Events: types in {@code .events} can be listened to by other modules.
 * Everything under {@code .internal} is private to this module.
 */
@ApplicationModule(
        displayName = "Weather & Alerts",
        allowedDependencies = {"shared", "identity", "farm", "crop", "notification"}
)
package lk.agritech.connect.weather;

import org.springframework.modulith.ApplicationModule;
