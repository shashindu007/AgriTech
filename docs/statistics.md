# Platform statistics

Owner: Winuka. Story ATC-096. Administrators see how the platform is used on the page
**Platform statistics** (`/admin/statistics`). It shows totals only: no names, no contact details and
no farm locations.

## The endpoint

`GET /api/admin/statistics?days=30` (administrators only). `days` is 7, 30 or 90; another number gives
400. Days are days in Sri Lanka, and the last one is today, so its number still grows.

## What each number means

| Number | Counts |
|--------|--------|
| Accounts | Accounts that can be used. Suspended and removed ones do not count. An account with two roles is in both roles, but once in the total. |
| Growing crops | Active crop cycles of all farmers |
| Listings for sale | Listings that buyers can see (`ACTIVE`) |
| Open orders | Agreed, but not completed or cancelled yet, whenever they were created |
| Agreed value | What both sides agreed for the open orders. **Not** completed sales. |
| Weather alerts | Alerts for today or later, one for each crop and day. Only crops that still grow, on plots that are in use. A farmer sees crops in one district with the same risk on the same day as one entry, so five bean plots count 5 here and show 1 to the farmer. |
| New orders | Orders created in the period |
| Completed orders | Orders completed in the period, also when they were created before it |
| Value of completed orders | Price × final quantity of those orders. The two sides pay each other directly, so it is what they confirmed, not what was paid. |
| Cancelled orders | Orders cancelled in the period |

The agreed value and the completed value are never added together: an order moves from one to the
other.

## Add a number

Each module counts its own data and offers it in its public API (`AccountStatisticsApi`,
`CropCyclesApi`, `MarketplaceStatisticsApi`, `WeatherApi`). `StatisticsService` in `admin` only puts
the totals together, so it never reads tables of another module. Return totals, never rows of people.
