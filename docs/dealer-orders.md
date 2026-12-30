# Orders and enquiries to agro-dealers (ATC-083)

Module `inputshop`. A dealer sees what farmers ordered or asked on **Orders I received** (`/shop/orders`), opened from
Home and from My shop, and changes the status. **Placing** an order or enquiry is ATC-082 and is not built yet.

| Endpoint | Who | What |
|----------|-----|------|
| `GET /api/inputshop/orders/received?status=&page=0&size=20` | dealer | the own orders, the newest first, with a count for every status |
| `GET /api/inputshop/orders/received/{id}` | dealer | one order, the shared contact details of the farmer, and `nextStatuses` |
| `POST /api/inputshop/orders/received/{id}/status` | dealer | the next step: `seenStatus`, `status`, and a `reason` for `CANCELLED` |

## Statuses

`NEW` is shown as **Received**.

| Kind | Steps |
|------|-------|
| `ORDER` | `NEW` → `CONFIRMED` → `READY` → `COMPLETED` |
| `ENQUIRY` | `NEW` → `COMPLETED` ("I answered it") |

- Both can be `CANCELLED` from every open status. Nothing comes after `COMPLETED` or `CANCELLED`.
- `InputOrderKind` is the only place with these rules. The website shows the `nextStatuses` of the answer, so a new
  step needs a change there and a text, but no rule on the website.
- `seenStatus` is the status on the dealer's screen. **409** `ORDER_CHANGED` when the order has another status by now, or
  when the step is not possible. The row is locked during the change.

## Rules

- **Only the own orders:** every query has the ID of the dealer. The order of another dealer is **404**.
- **The farmer:** the dealer sees only the contact details the farmer shares (`AccountsApi.findSharedContact`), and only
  on the page of one order.
- **Price:** `unit_price_lkr` is copied when the order is placed. A later price change does not change an old order.
- **Stock** does not change with an order. The requirements do not ask for it: the dealer changes the stock in My
  products.
- **Every step tells the farmer** (`ORDER_STATUS`) and writes an audit row (`INPUT_ORDER_STATUS_CHANGED`), all in one
  transaction. `ReceivedOrderService` only publishes `InputOrderStatusChanged`; one listener does each of the two.
- **The reason** of a cancellation is kept in the audit history and the notification: the ER diagram has no column for
  it.

## For ATC-082

- The tables `input_orders` and `input_order_items` are there, as in the ER diagram. Do not create them again. The
  collection preference has no column yet: add it in a new migration.
- Save the price of the product in `unit_price_lkr` and the sum in `total_lkr`. An enquiry can have no products and no
  total.
- `POST /api/inputshop/orders` and `GET /api/inputshop/orders/mine` are free for the farmer.
- Tell the dealer about a new order with a link to `/shop/orders/{id}`.
- The notification of the farmer leads to the shop of the dealer, or to `/supplies` when there is none. When the farmer
  has a page with these orders, change the link in `InputOrderNotificationListener`.
- An answer to an enquiry cannot be written in the app. The dealer needs a way to reach the farmer when the farmer
  shares nothing: decide this in ATC-082.
