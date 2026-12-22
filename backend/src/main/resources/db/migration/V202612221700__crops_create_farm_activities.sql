-- Farm activities (ER diagram, area 03; owned by the crops module). First used by ATC-018.

-- Work done for one crop cycle: watering, weeding, pest observations and so on. The owner is
-- the farmer of the cycle's plot. Only watering can have an amount, and the amount is optional.
CREATE TABLE farm_activities
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    crop_cycle_id BIGINT      NOT NULL,
    activity_type VARCHAR(20) NOT NULL,
    activity_date DATE        NOT NULL,
    water_amount  NUMERIC(12, 3),
    water_unit_id SMALLINT,
    notes         TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT farm_activities_pk PRIMARY KEY (id),
    CONSTRAINT farm_activities_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT farm_activities_water_unit_fk FOREIGN KEY (water_unit_id) REFERENCES units (id),
    CONSTRAINT farm_activities_type_check CHECK (activity_type IN
        ('WATERING', 'WEEDING', 'PRUNING', 'SPRAYING', 'FERTILIZING', 'PEST_OBSERVATION', 'OTHER')),
    CONSTRAINT farm_activities_water_amount_check CHECK (water_amount > 0),
    CONSTRAINT farm_activities_water_unit_check CHECK ((water_amount IS NULL) = (water_unit_id IS NULL)),
    CONSTRAINT farm_activities_only_watering_check CHECK (water_amount IS NULL OR activity_type = 'WATERING')
);

CREATE INDEX farm_activities_cycle_idx ON farm_activities (crop_cycle_id, activity_date);
