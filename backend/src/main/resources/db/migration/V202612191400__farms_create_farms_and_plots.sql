-- Farms and plots (ER diagram, area 02; owned by the farms module). First used by ATC-010.
-- Later stories add their own columns in new migrations: plot location (ATC-011), boundary and
-- calculated area (ATC-012), soil, irrigation and water source (ATC-014), and the plot_changes
-- history table (ATC-015).

-- A farm belongs to one farmer. A farmer cannot have two farms with the same name.
CREATE TABLE farms
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    farmer_id   BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    district_id SMALLINT     NOT NULL,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    village     VARCHAR(100),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT farms_pk PRIMARY KEY (id),
    CONSTRAINT farms_farmer_fk FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT farms_district_fk FOREIGN KEY (district_id) REFERENCES districts (id)
);

-- Also serves "my farms" (farmer_id first)
CREATE UNIQUE INDEX farms_farmer_name_uk ON farms (farmer_id, lower(name));

-- A piece of land on a farm. The area is kept as entered (value + unit) and always also in
-- square metres (docs/rules/backend.md), so areas in different units can be compared and added.
-- A removed plot is archived, not deleted, because crop records will point to it.
CREATE TABLE plots
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    farm_id      BIGINT         NOT NULL,
    name         VARCHAR(100)   NOT NULL,
    area_value   NUMERIC(12, 3) NOT NULL,
    area_unit_id SMALLINT       NOT NULL,
    area_sq_m    NUMERIC(14, 2) NOT NULL,
    archived_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT plots_pk PRIMARY KEY (id),
    CONSTRAINT plots_farm_fk FOREIGN KEY (farm_id) REFERENCES farms (id),
    CONSTRAINT plots_area_unit_fk FOREIGN KEY (area_unit_id) REFERENCES units (id),
    CONSTRAINT plots_area_value_check CHECK (area_value > 0),
    CONSTRAINT plots_area_sq_m_check CHECK (area_sq_m > 0)
);

-- Plot names are unique within a farm, among the plots still in use
CREATE UNIQUE INDEX plots_farm_name_uk ON plots (farm_id, lower(name)) WHERE archived_at IS NULL;
