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
| `income_count`, `income_total_lkr` | All income saved for the cycle (ATC-027); 0 when there is none |
| `result_lkr` | Income minus costs (ATC-028); null when the cycle has no cost or no income |

The view has one row for every cycle, also one without costs. It does not know the owner: the
service asks `FarmsApi.findOwnedPlotsWithRemoved` for the farmer's plots and reads only their rows,
so a crop of someone else is "not found" (404). Crops on a removed plot still count.

- A new expense category needs a new migration that changes both the check on `expenses` and this
  view, and a new value in `CostCategory`.
- New columns go at the end of the view, with `CREATE OR REPLACE VIEW`.

| Endpoint | What it gives |
|---|---|
| `GET /api/finance/cycles` | Every crop with its total: growing ones first, then the newest planting |
| `GET /api/finance/cycles/{id}/summary` | One crop; the kinds of cost with money spent, the largest first |

The page is **What my crops cost** (`/farm/costs`), linked from My farm. Each crop shows its
total, how many costs were saved and a bar for each kind of cost with its share. The total of the
growing crops is at the top. The income saved for the crop is below its costs.

## Income (ATC-027)

Money a farmer received is a row in **`farm_income`**, the only place income is saved.

- `source` is `SALE` (produce that was sold) or `OTHER` (any other farm income).
- `crop_cycle_id` is optional. With a crop, the money is in that crop's summary at once. Without one
  it is only in the farmer's own list and its total.
- A finished crop, also one on a removed plot, still takes income: produce is often sold later.
- `order_id` is only for sales completed in the app (see below). The form tells the farmer to add
  only sales made outside the app.

| Endpoint | What it does |
|---|---|
| `GET /api/finance/income` | All my income, the latest first |
| `POST /api/finance/income` | Saves income; 404 when the crop is not mine, 400 when a field breaks a rule |

The page is **My income** (`/farm/income`), linked from My farm.

### Sales completed in the app (ATC-072)

When an order is completed, marketplace sends `OrderCompleted` and `SaleIncomeListener` adds the
income: type `SALE`, the final amount, the order, the crop cycle and the day it was completed in Sri
Lanka. For a harvest, `HarvestsApi.findCropCycleId` gives the crop cycle. The list shows these rows
with the label "Sold in the app".

- It runs just after the order is saved, so the income can appear a moment later.
- `order_id` is unique and the insert skips an order that is already there, so the same event twice
  adds one row.
- If saving fails, the order stays completed and Spring Modulith keeps the event. It is sent again
  when the server starts (`republish-outstanding-events-on-restart`). This setting is for every
  `@ApplicationModuleListener`, so each one must be safe to run twice.
- The amount is what both sides agreed on. The app does not know if the buyer has paid.

## Money summary and printing (ATC-030)

The page **My money summary** (`/farm/summary`), linked from the costs and income pages, shows the
costs and income between two days, for all crops or one: costs by kind, income by type, the estimated
result and a row for each crop. The days and the crop are in the address, so a reload shows the same.

| Endpoint | What it gives |
|---|---|
| `GET /api/finance/summary?from=&to=&cropCycleId=` | Totals of these days, first and last day included. At most 5 years; 404 when the crop is not mine |

- The view **`farm_money_entries`** has one row for each cost and each income. The database adds the
  rows up, so a long period is as light as a short one.
- A cost has no farmer, only a crop cycle. The service passes in the farmer's own cycles, also those
  on removed plots.
- `resultLkr` is null while there is no cost or no income in these days, as in ATC-028.
- Income without a crop has its own row, and is left out when one crop is chosen.

**Printing** uses the browser's own print window, which can also save a PDF. No PDF library, and no
file on our server. `styles/print.css` sets A4 and has two classes for every page: `no-print` (only on
the screen) and `print-only` (only on paper). The menus, cards and tables have their own `@media print`
rules, so any page prints without the menus. The paper shows the name of the farmer, the days, the
day it was printed, and that it is an estimate and not an official document.

## Income minus costs (ATC-028)

`result_lkr` in the view is the saved income minus the saved costs of one crop, so a loss is below 0.
The API sends it as `resultLkr`.

- It is always labelled **Estimate**: it only knows what the farmer saved.
- With no cost or no income saved it is null, not 0. The page then says which records are missing.
- Income saved without a crop is in no result.

Each crop on **What my crops cost** shows it below the income, in words ("Rs 500 less than you spent").

## Expected and actual harvest (ATC-029)

Each crop on **What my crops cost** also shows what the farmer expected to harvest (`planned_quantity`,
ATC-021) next to what was harvested (ATC-022). The crops module adds up its own harvests and finance asks
for them with `CropYieldsApi.findYieldsOnPlots`; finance never reads the harvests table. The API sends it
as `harvest` in the two endpoints above.

| `state` | When | The page shows |
|---|---|---|
| `COMPARED` | Both are saved, in units of the same kind | Both numbers, a bar and the difference in words |
| `NO_EXPECTATION` | No expected harvest was saved | That it is not known |
| `NO_HARVEST` | No harvest was saved | What to save |
| `DIFFERENT_UNITS` | At least one harvest is in another kind of unit | That they cannot be compared |

- Everything is in the unit of the expected harvest. Tonnes and grams become kilograms through
  `units.to_base_factor`. Pieces never become kilograms.
- A part of the harvest is never shown as all of it: with 100 kg and 30 pieces there is no number.
- The harvested quantity includes what was lost, and the loss is shown below it.
- The expected harvest is always labelled **Estimate**. While the crop grows, the page says "so far".
