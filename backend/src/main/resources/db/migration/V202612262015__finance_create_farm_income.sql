-- Money a farmer received (ATC-027, ER diagram area 03; owned by the finance module).
--
-- crop_cycle_id is empty when the income belongs to no crop, or the farmer does not know which.
-- order_id is set only when a completed sale adds the row (ATC-072); it is unique, so the same
-- sale can never be added twice.
CREATE TABLE farm_income
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY,
    farmer_id     BIGINT         NOT NULL,
    crop_cycle_id BIGINT,
    order_id      BIGINT,
    source        VARCHAR(20)    NOT NULL,
    amount_lkr    NUMERIC(12, 2) NOT NULL,
    income_date   DATE           NOT NULL,
    description   VARCHAR(200),
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT farm_income_pk PRIMARY KEY (id),
    CONSTRAINT farm_income_farmer_fk FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT farm_income_cycle_fk FOREIGN KEY (crop_cycle_id) REFERENCES crop_cycles (id),
    CONSTRAINT farm_income_order_fk FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT farm_income_order_unique UNIQUE (order_id),
    CONSTRAINT farm_income_source_check CHECK (source IN ('SALE', 'OTHER')),
    CONSTRAINT farm_income_order_is_sale_check CHECK (order_id IS NULL OR source = 'SALE'),
    CONSTRAINT farm_income_amount_check CHECK (amount_lkr > 0)
);

CREATE INDEX farm_income_farmer_idx ON farm_income (farmer_id, income_date);
CREATE INDEX farm_income_cycle_idx ON farm_income (crop_cycle_id);

-- The same view as before with two income columns at the end. They are subqueries, because a
-- second join would repeat each cost once for every income row and make the totals too big.
CREATE OR REPLACE VIEW crop_cycle_summary AS
SELECT c.id                                                                      AS crop_cycle_id,
       c.plot_id,
       c.crop_id,
       c.status,
       c.planting_date,
       count(e.id)                                                               AS expense_count,
       coalesce(sum(e.amount_lkr), 0.00)                                            AS expense_total_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'SEED'), 0.00)         AS seed_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'FERTILIZER'), 0.00)   AS fertilizer_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'PESTICIDE'), 0.00)    AS pesticide_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'LABOUR'), 0.00)       AS labour_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'MACHINERY'), 0.00)    AS machinery_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'TRANSPORT'), 0.00)    AS transport_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'WATER'), 0.00)        AS water_lkr,
       coalesce(sum(e.amount_lkr) FILTER (WHERE e.category = 'OTHER'), 0.00)        AS other_lkr,
       min(e.expense_date)                                                       AS first_expense_date,
       max(e.expense_date)                                                       AS last_expense_date,
       (SELECT count(*) FROM farm_income i WHERE i.crop_cycle_id = c.id)         AS income_count,
       (SELECT coalesce(sum(i.amount_lkr), 0.00)
        FROM farm_income i
        WHERE i.crop_cycle_id = c.id)                                            AS income_total_lkr
FROM crop_cycles c
         LEFT JOIN expenses e ON e.crop_cycle_id = c.id
GROUP BY c.id;
