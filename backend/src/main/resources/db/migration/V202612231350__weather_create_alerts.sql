-- Rule-based weather alerts (ATC-034; ER diagram, area 04; owned by the weather module).
-- An alert says that there is a risk. It never says that something will happen.

-- What counts as a risk. A rule without a crop or stage is for every crop or stage.
--
-- The numbers are a first choice and are NOT confirmed by an agriculture officer yet. 50 mm: in the
-- Open-Meteo forecasts of one year (Dec 2025 to Nov 2026) six towns reached it on 1 to 7 days, and
-- 100 mm almost never. Heat and wind are switched off until an officer gives the numbers, because
-- one number does not fit both Nuwara Eliya and Anuradhapura.
-- To change a rule, add a new migration that updates it.
CREATE TABLE weather_alert_rules
(
    id              INTEGER GENERATED ALWAYS AS IDENTITY,
    crop_id         INTEGER,
    crop_stage      VARCHAR(20),
    condition       VARCHAR(30)   NOT NULL,
    -- mm of rain in a day, °C, or km/h
    threshold_value NUMERIC(7, 2) NOT NULL,
    message_en      VARCHAR(200)  NOT NULL,
    message_si      VARCHAR(200)  NOT NULL,
    -- Empty until a fluent speaker has written it
    message_ta      VARCHAR(200),
    is_active       BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT weather_alert_rules_pk PRIMARY KEY (id),
    CONSTRAINT weather_alert_rules_crop_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT weather_alert_rules_stage_check CHECK (crop_stage IN
        ('LAND_PREP', 'PLANTING', 'GROWING', 'FLOWERING', 'HARVESTING')),
    CONSTRAINT weather_alert_rules_condition_check CHECK (condition IN ('HEAVY_RAIN', 'HIGH_TEMP', 'STRONG_WIND')),
    CONSTRAINT weather_alert_rules_threshold_check CHECK (threshold_value > 0)
);

INSERT INTO weather_alert_rules (condition, threshold_value, message_en, message_si, is_active)
VALUES ('HEAVY_RAIN', 50, 'Risk of heavy rain', 'තද වැසි අවදානමක්', TRUE),
       ('HIGH_TEMP', 35, 'Risk of high temperature', 'අධික උෂ්ණත්ව අවදානමක්', FALSE),
       ('STRONG_WIND', 50, 'Risk of strong wind', 'තද සුළං අවදානමක්', FALSE);

-- One alert for one crop, rule and day. The job runs every hour and updates the same row.
--
-- Not the same as the ER diagram: forecast_value and forecast_fetched_at replace forecast_id and
-- message. A forecast row is overwritten by the next forecast, so an alert would later point to
-- another number, and one saved text cannot be shown in three languages. Update the ER diagram.
CREATE TABLE weather_alerts
(
    id                  BIGINT GENERATED ALWAYS AS IDENTITY,
    plot_id             BIGINT        NOT NULL,
    crop_cycle_id       BIGINT        NOT NULL,
    rule_id             INTEGER       NOT NULL,
    forecast_date       DATE          NOT NULL,
    forecast_value      NUMERIC(7, 2) NOT NULL,
    forecast_fetched_at TIMESTAMPTZ   NOT NULL,
    -- A newer forecast shows no risk any more. Empty again when the risk comes back.
    withdrawn_at        TIMESTAMPTZ,
    -- The farmer has seen it and does not want to see it again
    dismissed_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT weather_alerts_pk PRIMARY KEY (id),
    CONSTRAINT weather_alerts_plot_fk FOREIGN KEY (plot_id) REFERENCES plots (id),
    CONSTRAINT weather_alerts_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT weather_alerts_rule_fk FOREIGN KEY (rule_id) REFERENCES weather_alert_rules (id),
    CONSTRAINT weather_alerts_cycle_rule_day_uk UNIQUE (crop_cycle_id, rule_id, forecast_date)
);

CREATE INDEX weather_alerts_plot_day_idx ON weather_alerts (plot_id, forecast_date);
