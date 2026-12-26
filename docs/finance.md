# Farm finance

What a farmer's crops cost, and later what they earned (ATC-026 to ATC-030). Code: backend module
`finance`, frontend `features/finance`. Only farmers, and only for crops on their own plots.

## Expense totals (ATC-026)

The costs themselves are saved by the crops module (`expenses`, ATC-019 and ATC-020). Finance never
stores a total: the view **`crop_cycle_summary`** adds them up each time it is read, so a cost that
is added or corrected is in the total at once and nothing can drift.

| Column | What it is |
|---|---|
| `crop_cycle_id`, `plot_id`, `crop_id`, `status`, `planting_date` | From `crop_cycles` |
| `expense_count`, `expense_total_lkr` | All costs of the cycle; 0 when there is none |
| `seed_lkr` … `other_lkr` | One column for each category of `expenses_category_check` |
| `first_expense_date`, `last_expense_date` | Null when there is no cost |

The view has one row for every cycle, also one without costs. It does not know the owner: the
service asks `FarmsApi.findOwnedPlotsWithRemoved` for the farmer's plots and reads only their rows,
so a crop of someone else is "not found" (404). Crops on a removed plot still count.

- A new expense category needs a new migration that changes both the check on `expenses` and this
  view, and a new value in `CostCategory`.
- Income (ATC-027) adds its columns at the end with `CREATE OR REPLACE VIEW`.

| Endpoint | What it gives |
|---|---|
| `GET /api/finance/cycles` | Every crop with its total: growing ones first, then the newest planting |
| `GET /api/finance/cycles/{id}/summary` | One crop; the kinds of cost with money spent, the largest first |

The page is **What my crops cost** (`/farm/costs`), linked from My farm. Each crop shows its
total, how many costs were saved and a bar for each kind of cost with its share. The total of the
growing crops is at the top.
