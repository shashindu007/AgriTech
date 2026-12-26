-- The change history of a plot (ATC-015, ER diagram area 02; owned by the farms module).
--
-- The farmer sees it on the plot: when it was added, each change to its name, area, place, soil
-- and water, and when it was removed. One save makes one row per field that changed, all with the
-- same changed_at (the time of the transaction), so the website can show them together.
--
-- The place of a plot is private: a LOCATION row only says whether a place was saved before and
-- after ('SET' or NULL), never the coordinates. The admin audit history (audit_logs) is separate
-- and is not shown to farmers.
CREATE TABLE plot_changes
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    plot_id    BIGINT       NOT NULL,
    changed_by BIGINT       NOT NULL,
    changed_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    kind       VARCHAR(10)  NOT NULL,
    field      VARCHAR(20),
    old_value  VARCHAR(120),
    new_value  VARCHAR(120),
    CONSTRAINT plot_changes_pk PRIMARY KEY (id),
    -- Plots are archived, not deleted; the cascade only matters if one is ever deleted
    CONSTRAINT plot_changes_plot_fk FOREIGN KEY (plot_id) REFERENCES plots (id) ON DELETE CASCADE,
    CONSTRAINT plot_changes_changed_by_fk FOREIGN KEY (changed_by) REFERENCES users (id),
    CONSTRAINT plot_changes_kind_check CHECK (kind IN ('ADDED', 'CHANGED', 'REMOVED')),
    CONSTRAINT plot_changes_field_check
        CHECK (field IN ('NAME', 'AREA', 'AREA_METHOD', 'LOCATION', 'SOIL_TYPE', 'IRRIGATION', 'WATER_SOURCE')),
    -- Only a change names a field
    CONSTRAINT plot_changes_field_needed_check CHECK ((kind = 'CHANGED') = (field IS NOT NULL)),
    -- Never coordinates
    CONSTRAINT plot_changes_location_check
        CHECK (field <> 'LOCATION' OR (coalesce(old_value, 'SET') = 'SET' AND coalesce(new_value, 'SET') = 'SET'))
);

-- Newest save first for one plot; the changes of one save in the order they were made
CREATE INDEX plot_changes_plot_idx ON plot_changes (plot_id, changed_at DESC, id);

-- Plots from before this story start their history when they were added (and removed)
INSERT INTO plot_changes (plot_id, changed_by, changed_at, kind)
SELECT p.id, f.farmer_id, p.created_at, 'ADDED'
FROM plots p
         JOIN farms f ON f.id = p.farm_id;

INSERT INTO plot_changes (plot_id, changed_by, changed_at, kind)
SELECT p.id, f.farmer_id, p.archived_at, 'REMOVED'
FROM plots p
         JOIN farms f ON f.id = p.farm_id
WHERE p.archived_at IS NOT NULL;
