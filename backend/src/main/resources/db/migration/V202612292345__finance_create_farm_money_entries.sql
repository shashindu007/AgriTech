-- Every cost and every income of a farmer in one list, one row for each (ATC-030; owned by the
-- finance module). The money summary adds up the rows of the days that were asked for.
--
-- A view, not a copy: it always matches the expenses (owned by crops) and farm_income. The type of a
-- cost is its category, the type of an income its source. farmer_id is empty for a cost: the finance
-- module asks FarmsApi which plots the farmer has, and so knows their crop cycles. crop_cycle_id is
-- empty for income that belongs to no crop.
--
-- No new index: expenses_cycle_idx and farm_income_farmer_idx already hold the owner and the day.
CREATE VIEW farm_money_entries AS
SELECT 'COST'         AS kind,
       e.category     AS type,
       e.crop_cycle_id,
       CAST(NULL AS BIGINT) AS farmer_id,
       e.amount_lkr,
       e.expense_date AS entry_date
FROM expenses e
UNION ALL
SELECT 'INCOME'      AS kind,
       i.source      AS type,
       i.crop_cycle_id,
       i.farmer_id,
       i.amount_lkr,
       i.income_date AS entry_date
FROM farm_income i;
