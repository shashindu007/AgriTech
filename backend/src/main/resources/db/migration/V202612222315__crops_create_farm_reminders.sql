-- Task reminders (ER diagram, area 03; owned by the crops module). First used by ATC-036.
-- show_weather comes with the story that uses it (ATC-037).

-- A repeating reminder has one OPEN row: the next one. Finishing or skipping it adds the row
-- after it. repeat_rule is written by RepeatRule: 'FREQ=DAILY;INTERVAL=3;UNTIL=20270301'.
-- A reminder for a crop also has the plot of that crop. DISMISSED means skipped or removed.
CREATE TABLE farm_reminders
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    farmer_id     BIGINT      NOT NULL,
    crop_cycle_id BIGINT,
    plot_id       BIGINT,
    reminder_type VARCHAR(20) NOT NULL,
    title         VARCHAR(120),
    due_at        TIMESTAMPTZ NOT NULL,
    repeat_rule   VARCHAR(60),
    status        VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT farm_reminders_pk PRIMARY KEY (id),
    CONSTRAINT farm_reminders_farmer_fk FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT farm_reminders_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT farm_reminders_plot_fk FOREIGN KEY (plot_id) REFERENCES plots (id),
    CONSTRAINT farm_reminders_type_check CHECK (reminder_type IN
        ('PLANTING', 'WATERING', 'FERTILIZER', 'HARVEST', 'OTHER')),
    CONSTRAINT farm_reminders_status_check CHECK (status IN ('OPEN', 'DONE', 'DISMISSED')),
    CONSTRAINT farm_reminders_title_check CHECK (reminder_type <> 'OTHER' OR title IS NOT NULL),
    CONSTRAINT farm_reminders_place_check CHECK (reminder_type = 'OTHER' OR plot_id IS NOT NULL),
    CONSTRAINT farm_reminders_cycle_plot_check CHECK (crop_cycle_id IS NULL OR plot_id IS NOT NULL)
);

CREATE INDEX farm_reminders_farmer_idx ON farm_reminders (farmer_id, status, due_at);
CREATE INDEX farm_reminders_cycle_idx ON farm_reminders (crop_cycle_id);
CREATE INDEX farm_reminders_plot_idx ON farm_reminders (plot_id);
