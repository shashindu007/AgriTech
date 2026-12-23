-- Produce listings (ER diagram, area 07; owned by the marketplace module). First used by ATC-054.
-- Later stories add their own columns in new migrations: approx_location (needs the farm location,
-- ATC-011), and the asking price, minimum order, delivery option, offer deadline and production
-- claim (ATC-055 onwards).

-- A listing is from a recorded harvest, or clearly marked as planned (then it points to the crop
-- cycle). The quantity of a recorded harvest is also added to harvests.quantity_committed, so
-- the same produce cannot be listed twice.
CREATE TABLE produce_listings
(
    id                 BIGINT GENERATED ALWAYS AS IDENTITY,
    farmer_id          BIGINT         NOT NULL,
    listing_kind       VARCHAR(20)    NOT NULL,
    harvest_id         BIGINT,
    crop_cycle_id      BIGINT,
    crop_id            INTEGER        NOT NULL,
    variety_id         INTEGER,
    grade_id           INTEGER,
    quantity_total     NUMERIC(12, 3) NOT NULL,
    quantity_available NUMERIC(12, 3) NOT NULL,
    unit_id            SMALLINT       NOT NULL,
    ready_date         DATE           NOT NULL,
    district_id        SMALLINT       NOT NULL,
    status             VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    version            INTEGER        NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT produce_listings_pk PRIMARY KEY (id),
    CONSTRAINT produce_listings_farmer_fk FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT produce_listings_harvest_fk FOREIGN KEY (harvest_id) REFERENCES harvests (id),
    CONSTRAINT produce_listings_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT produce_listings_crop_fk FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT produce_listings_variety_fk FOREIGN KEY (variety_id) REFERENCES crop_varieties (id),
    CONSTRAINT produce_listings_grade_fk FOREIGN KEY (grade_id) REFERENCES quality_grades (id),
    CONSTRAINT produce_listings_unit_fk FOREIGN KEY (unit_id) REFERENCES units (id),
    CONSTRAINT produce_listings_district_fk FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT produce_listings_kind_check CHECK (listing_kind IN ('HARVESTED', 'PLANNED')),
    CONSTRAINT produce_listings_source_check CHECK
        ((listing_kind = 'HARVESTED' AND harvest_id IS NOT NULL)
            OR (listing_kind = 'PLANNED' AND harvest_id IS NULL AND crop_cycle_id IS NOT NULL)),
    CONSTRAINT produce_listings_status_check CHECK (status IN
        ('DRAFT', 'ACTIVE', 'PAUSED', 'SOLD_OUT', 'CLOSED', 'REMOVED')),
    CONSTRAINT produce_listings_total_check CHECK (quantity_total > 0),
    CONSTRAINT produce_listings_available_check CHECK
        (quantity_available >= 0 AND quantity_available <= quantity_total)
);

CREATE INDEX produce_listings_farmer_idx ON produce_listings (farmer_id, created_at DESC);
CREATE INDEX produce_listings_harvest_idx ON produce_listings (harvest_id);
CREATE INDEX produce_listings_cycle_idx ON produce_listings (crop_cycle_id);
