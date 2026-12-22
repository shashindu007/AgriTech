-- Crop cycles and their stage changes (ER diagram, area 03; owned by the crops module).
-- First used by ATC-016. The stage change screen is ATC-017.

-- One planting of one crop on one plot. A plot can have many cycles over time (ATC-016), so
-- plot_id is not unique. The owner is the farmer of the plot's farm: ask FarmsApi.
-- planned_quantity is a plan, never an actual harvest (ATC-021).
CREATE TABLE crop_cycles
(
    id                    BIGINT GENERATED ALWAYS AS IDENTITY,
    plot_id               BIGINT      NOT NULL,
    crop_id               INTEGER     NOT NULL,
    variety_id            INTEGER,
    season                VARCHAR(20),
    planting_date         DATE        NOT NULL,
    expected_harvest_date DATE        NOT NULL,
    planned_quantity      NUMERIC(12, 3),
    planned_unit_id       SMALLINT,
    current_stage         VARCHAR(20) NOT NULL DEFAULT 'LAND_PREP',
    status                VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    notes                 TEXT,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT crop_cycles_pk PRIMARY KEY (id),
    CONSTRAINT crop_cycles_plot_fk FOREIGN KEY (plot_id) REFERENCES plots (id),
    CONSTRAINT crop_cycles_crop_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT crop_cycles_variety_fk FOREIGN KEY (variety_id) REFERENCES crop_varieties (id),
    CONSTRAINT crop_cycles_planned_unit_fk FOREIGN KEY (planned_unit_id) REFERENCES units (id),
    CONSTRAINT crop_cycles_season_check CHECK (season IN ('YALA', 'MAHA', 'OTHER')),
    CONSTRAINT crop_cycles_stage_check CHECK (current_stage IN
        ('LAND_PREP', 'PLANTING', 'GROWING', 'FLOWERING', 'HARVESTING', 'COMPLETED')),
    CONSTRAINT crop_cycles_status_check CHECK (status IN ('ACTIVE', 'COMPLETED', 'ABANDONED')),
    CONSTRAINT crop_cycles_dates_check CHECK (expected_harvest_date >= planting_date),
    CONSTRAINT crop_cycles_planned_quantity_check CHECK (planned_quantity > 0),
    CONSTRAINT crop_cycles_planned_unit_check CHECK ((planned_quantity IS NULL) = (planned_unit_id IS NULL))
);

CREATE INDEX crop_cycles_plot_idx ON crop_cycles (plot_id);

-- When the crop moved to each stage, and who moved it. The first row is written together with
-- the cycle, so the history always starts with the first stage.
CREATE TABLE crop_stage_changes
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    crop_cycle_id BIGINT      NOT NULL,
    stage         VARCHAR(20) NOT NULL,
    changed_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    changed_by    BIGINT      NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT crop_stage_changes_pk PRIMARY KEY (id),
    CONSTRAINT crop_stage_changes_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT crop_stage_changes_changed_by_fk FOREIGN KEY (changed_by) REFERENCES users (id),
    CONSTRAINT crop_stage_changes_stage_check CHECK (stage IN
        ('LAND_PREP', 'PLANTING', 'GROWING', 'FLOWERING', 'HARVESTING', 'COMPLETED'))
);

CREATE INDEX crop_stage_changes_cycle_idx ON crop_stage_changes (crop_cycle_id, changed_at);
