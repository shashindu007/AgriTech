-- Income minus costs of each crop cycle (ATC-028).
--
-- The same view as before with result_lkr at the end. It is empty until the cycle has at least one
-- cost and one income row: with one side missing, the number would look like a real profit or loss.
CREATE OR REPLACE VIEW crop_cycle_summary AS
SELECT s.*,
       CASE
           WHEN s.expense_count > 0 AND s.income_count > 0
               THEN s.income_total_lkr - s.expense_total_lkr
           END AS result_lkr
FROM (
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
    GROUP BY c.id
) s;
