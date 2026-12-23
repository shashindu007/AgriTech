-- Costs and used inputs of a crop cycle (ER diagram, area 03; owned by the crops module).
-- First used by ATC-019 (fertilizer). The other costs are ATC-020.

-- Money spent on a crop cycle. Costs live only here, so nothing is counted twice: an input
-- usage points to its cost. activity_id is the work that was paid for, when there is one.
CREATE TABLE expenses
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    crop_cycle_id BIGINT         NOT NULL,
    activity_id   BIGINT,
    category      VARCHAR(20)    NOT NULL,
    amount_lkr    NUMERIC(12, 2) NOT NULL,
    expense_date  DATE           NOT NULL,
    description   VARCHAR(200),
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT expenses_pk PRIMARY KEY (id),
    CONSTRAINT expenses_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT expenses_activity_fk FOREIGN KEY (activity_id) REFERENCES farm_activities (id),
    CONSTRAINT expenses_category_check CHECK (category IN
        ('SEED', 'FERTILIZER', 'PESTICIDE', 'LABOUR', 'MACHINERY', 'TRANSPORT', 'WATER', 'OTHER')),
    CONSTRAINT expenses_amount_check CHECK (amount_lkr > 0)
);

CREATE INDEX expenses_cycle_idx ON expenses (crop_cycle_id, expense_date);
CREATE INDEX expenses_activity_idx ON expenses (activity_id);

-- What was put on the crop during an activity, as the farmer entered it. We never suggest an
-- amount. input_product_id gets its foreign key when the input shop (Release 2) adds its table.
CREATE TABLE input_usages
(
    id               BIGINT GENERATED ALWAYS AS IDENTITY,
    activity_id      BIGINT         NOT NULL,
    input_type       VARCHAR(20)    NOT NULL,
    product_name     VARCHAR(100)   NOT NULL,
    input_product_id BIGINT,
    quantity         NUMERIC(12, 3) NOT NULL,
    unit_id          SMALLINT       NOT NULL,
    expense_id       BIGINT,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT input_usages_pk PRIMARY KEY (id),
    CONSTRAINT input_usages_activity_fk FOREIGN KEY (activity_id) REFERENCES farm_activities (id),
    CONSTRAINT input_usages_unit_fk FOREIGN KEY (unit_id) REFERENCES units (id),
    CONSTRAINT input_usages_expense_fk FOREIGN KEY (expense_id) REFERENCES expenses (id),
    CONSTRAINT input_usages_expense_unique UNIQUE (expense_id),
    CONSTRAINT input_usages_type_check CHECK (input_type IN ('SEED', 'FERTILIZER', 'PESTICIDE', 'OTHER')),
    CONSTRAINT input_usages_quantity_check CHECK (quantity > 0)
);

CREATE INDEX input_usages_activity_idx ON input_usages (activity_id);
