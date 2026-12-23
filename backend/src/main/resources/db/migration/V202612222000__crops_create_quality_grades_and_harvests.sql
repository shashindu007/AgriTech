-- Quality grades and actual harvests (ER diagram, area 03; owned by the crops module).
-- First used by ATC-022. Produce listings (ATC-054) use both tables too.

-- A grade without a crop is for all crops.
CREATE TABLE quality_grades
(
    id          INTEGER GENERATED ALWAYS AS IDENTITY,
    crop_id     INTEGER,
    code        VARCHAR(10) NOT NULL,
    description VARCHAR(200),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT quality_grades_pk PRIMARY KEY (id),
    CONSTRAINT quality_grades_crop_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT quality_grades_crop_code_unique UNIQUE NULLS NOT DISTINCT (crop_id, code)
);

-- The codes of the ER diagram. No description: the team has not agreed what each one means.
INSERT INTO quality_grades (code)
VALUES ('A'), ('B'), ('C');

-- What was really harvested. The expected harvest is crop_cycles.planned_quantity (ATC-021).
-- quantity_kg is for totals; it is empty when the unit is not a weight (pieces).
-- quantity_committed is the part already put in listings.
CREATE TABLE harvests
(
    id                 BIGINT GENERATED ALWAYS AS IDENTITY,
    crop_cycle_id      BIGINT         NOT NULL,
    harvest_date       DATE           NOT NULL,
    quantity           NUMERIC(12, 3) NOT NULL,
    unit_id            SMALLINT       NOT NULL,
    quantity_kg        NUMERIC(12, 3),
    grade_id           INTEGER,
    loss_quantity      NUMERIC(12, 3),
    loss_reason        VARCHAR(200),
    quantity_committed NUMERIC(12, 3) NOT NULL DEFAULT 0,
    notes              TEXT,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT harvests_pk PRIMARY KEY (id),
    CONSTRAINT harvests_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT harvests_unit_fk FOREIGN KEY (unit_id) REFERENCES units (id),
    CONSTRAINT harvests_grade_fk FOREIGN KEY (grade_id) REFERENCES quality_grades (id),
    CONSTRAINT harvests_quantity_check CHECK (quantity > 0),
    CONSTRAINT harvests_quantity_kg_check CHECK (quantity_kg > 0),
    CONSTRAINT harvests_loss_check CHECK (loss_quantity > 0),
    CONSTRAINT harvests_committed_check CHECK
        (quantity_committed >= 0 AND quantity_committed <= quantity - COALESCE(loss_quantity, 0))
);

CREATE INDEX harvests_cycle_idx ON harvests (crop_cycle_id, harvest_date);
