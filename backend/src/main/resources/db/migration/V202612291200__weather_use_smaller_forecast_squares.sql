-- Forecast squares of about 1 km instead of 11 km (ATC-031).
--
-- Plots now have their own forecast. On 29 Dec 2026 four points in one 11 km square near Nuwara
-- Eliya had highest temperatures from 17.7 to 20.5 degrees, so one forecast cannot stand for all.
--
-- The rows with the old, larger keys are never read again. They are only saved copies of the
-- forecast: the next request or the hourly job gets new ones.
DELETE FROM weather_forecasts;

COMMENT ON COLUMN weather_forecasts.grid_key IS
    'Latitude and longitude rounded to 0.01 (about 1 km), for example 7.29,80.63. Places in one square share a forecast.';
COMMENT ON COLUMN weather_forecasts.latitude IS
    'The point the forecast was asked for. For a plot or a map point it is rounded to 3 decimals (about 100 m), never the exact place.';
COMMENT ON COLUMN weather_forecasts.longitude IS
    'See latitude.';
