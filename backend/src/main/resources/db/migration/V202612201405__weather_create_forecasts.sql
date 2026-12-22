-- Saved weather forecasts (ER diagram, area 04; owned by the weather module). First used by ATC-032.
--
-- One row per place and day. A refresh updates the row instead of adding a second one. The saved rows
-- are also the fallback when Open-Meteo cannot be reached, so they are kept after they get old.
--
-- A measurement the source does not give stays NULL. It is never guessed and never stored as 0.
CREATE TABLE weather_forecasts
(
    id                   BIGINT GENERATED ALWAYS AS IDENTITY,
    -- Latitude and longitude rounded to 0.1, for example '7.3,80.6'. Places in one square share a forecast.
    grid_key             VARCHAR(20)   NOT NULL,
    -- The exact point the forecast was asked for. Not the rounded one: in the hills that can be a
    -- few hundred metres higher, which makes the temperature several degrees wrong.
    latitude             NUMERIC(8, 5) NOT NULL,
    longitude            NUMERIC(8, 5) NOT NULL,
    source               VARCHAR(20)   NOT NULL,
    forecast_date        DATE          NOT NULL,
    temp_min_c           NUMERIC(5, 2),
    temp_max_c           NUMERIC(5, 2),
    rain_mm              NUMERIC(7, 2),
    rain_probability_pct SMALLINT,
    wind_kmh             NUMERIC(6, 2),
    humidity_pct         SMALLINT,
    -- When the source made the forecast. NULL: Open-Meteo does not send it.
    issued_at            TIMESTAMPTZ,
    -- When we got the forecast from the source
    fetched_at           TIMESTAMPTZ   NOT NULL,
    CONSTRAINT weather_forecasts_pk PRIMARY KEY (id),
    CONSTRAINT weather_forecasts_place_day_uk UNIQUE (grid_key, forecast_date, source),
    CONSTRAINT weather_forecasts_rain_check CHECK (rain_mm >= 0),
    CONSTRAINT weather_forecasts_rain_probability_check CHECK (rain_probability_pct BETWEEN 0 AND 100),
    CONSTRAINT weather_forecasts_wind_check CHECK (wind_kmh >= 0),
    CONSTRAINT weather_forecasts_humidity_check CHECK (humidity_pct BETWEEN 0 AND 100)
);
