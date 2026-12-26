-- Money totals of each crop cycle (ATC-026, ER diagram area 04; owned by the finance module).
--
-- A view, not stored totals: it always matches the expenses (owned by crops), so a cost that is
-- added or corrected is in the total at once and nothing can drift. One row per crop cycle, also
-- a cycle without any cost (all totals 0). The categories are the fixed list of
-- expenses_category_check; a new category needs a new column here too.
--
-- The owner is not here: the finance module checks the plot with FarmsApi first. Income
-- (ATC-027) adds its own columns with CREATE OR REPLACE VIEW, at the end of the list.
CREATE VIEW crop_cycle_summary AS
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
       max(e.expense_date)                                                       AS last_expense_date
FROM crop_cycles c
         LEFT JOIN expenses e ON e.crop_cycle_id = c.id
GROUP BY c.id;
