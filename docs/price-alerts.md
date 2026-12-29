# Price alerts

A farmer chooses a price once, for example "Beans, wholesale, any market, Rs 350 or more for 1 kg". The bell tells
them when a new market report reaches it (ATC-052). Owner: Kalshan. Code: backend module `prices`, frontend
`features/prices`. Only farmers have price alerts, and they see only their own.

An alert compares **reference prices**. Never call one an offer, a sale price or "live", and never promise that
somebody pays it.

## Rules

| Rule | Details |
|------|---------|
| What an alert waits for | Crop, price type, unit, direction (`AT_OR_ABOVE` or `AT_OR_BELOW`) and price. The market is optional: without one, every market counts |
| Same unit only | Rs 350 for a kilogram is not Rs 350 for a piece. No unit is converted |
| Which price is compared | The average. Without it, the lowest price for "or more" and the highest for "or less". When that is missing too, the report is skipped |
| One message | Then the alert is off and shows "Reached". The farmer can switch it on again |
| Messages switched off | A farmer can switch price alerts off in the notification settings (ATC-086). A reached alert then only shows "Reached" on the page |
| Only new reports | A price that is already saved never sends a message. The form shows the latest price and says when it already reaches the target |
| Old reports | A report from more than 7 days ago sends nothing |
| Limits | 20 active alerts, and one active alert for the same crop, market, price type, unit and direction |
| Changes | Only the direction and the price. Another crop, market or unit is a new alert |

## How a new price is checked

1. The service that saves prices publishes an event in the same transaction: `PricesSaved` for an uploaded file or a
   typed price, `PriceCorrected` for a correction.
2. `PriceAlertListener` runs after the commit, so a failed alert never undoes a price upload.
3. `PriceAlertCheckService` finds the active alerts for the new prices with one query. `PriceTarget` decides whether a
   price reaches the target. When several do, the farmer hears about the best one.
4. Each alert has its own transaction: it is switched off and its notification is saved, or neither. When one fails,
   the others still go out. The event then stays open, and it is sent again when the server restarts.

The same price is never told twice: the check skips prices that were saved before the alert was last reached. An alert
that is switched on again waits for a new or corrected price.

**A new way to save prices**, for example an automatic import, only has to publish `PricesSaved` in its transaction.

## Endpoints

| Request | Answer |
|---------|--------|
| `GET /api/prices/alerts` | My active alerts, then the last ones that were reached |
| `POST /api/prices/alerts` | 201. 400 for a crop, market, unit or price that cannot be used. 409 for a second one, or more than 20 |
| `PUT /api/prices/alerts/{id}` | New direction and price. Also switches a reached alert on. 409 as above |
| `POST /api/prices/alerts/{id}/reactivate` | Switches a reached alert on. A second call changes nothing. 409 as above |
| `DELETE /api/prices/alerts/{id}` | 204 |

An alert of someone else is 404. Everybody who is not a farmer gets 403.

## On the website

The page is **Price alerts** (`/prices/alerts`). Farmers open it from Reference prices, and a new alert starts with the
crop, market and price type they looked at. The notification opens the page with `?alert=17`, which points at that alert.

The table is `price_alerts`. Its column `unit_id` is not in the ER diagram
([open decisions](rules/README.md#open-decisions), row 13).
