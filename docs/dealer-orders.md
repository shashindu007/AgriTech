# Orders and enquiries to agro-dealers (ATC-082, ATC-083)

Module `inputshop`. A dealer sees what farmers ordered or asked on **Orders I received** (`/shop/orders`), opened from
Home and from My shop, and changes the status. Farmers place them on the page of a product (see below).

| Endpoint | Who | What |
|----------|-----|------|
| `POST /api/inputshop/orders` | farmer | sends an order or enquiry about one product |
| `GET /api/inputshop/orders/mine?page=0&size=20` | farmer | the own orders and enquiries, the newest first |
| `GET /api/inputshop/orders/mine/{id}` | farmer | one of them, with the dealer |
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
- **Every step tells the farmer** (`ORDER_STATUS`, with a link to `/supplies/orders/{id}`) and writes an audit row
  (`INPUT_ORDER_STATUS_CHANGED`), all in one transaction. `ReceivedOrderService` only publishes
  `InputOrderStatusChanged`; one listener does each of the two.
- **The reason** of a cancellation is kept in the audit history and the notification: the ER diagram has no column for
  it.

## Placing an order or enquiry (ATC-082)

A farmer opens a product (`/supplies/{id}`) and chooses **Order it** or **Ask the dealer**. The farmer's own orders are
at `/supplies/orders`, opened from Farm supplies.

- **An order** needs `quantity`, `seenPriceLkr` and `collection` (`PICKUP` or `DELIVERY`, only a wish). The message is
  optional.
- **An enquiry** needs only a `message`. It is saved with the product and its price, but without a total. It is also
  possible for a product that is out of stock.
- **404** when farmers cannot see the product now. **409** `PRICE_CHANGED` when the price is not `seenPriceLkr` any
  more, `CONFLICT` when there are fewer packages in stock (the number is not told), and `OWN_LISTING` for the own
  product.
- **The dealer is told** with a link to `/shop/orders/{id}`, and an audit row `INPUT_ORDER_PLACED` is written. The audit
  row does not have the message, because farmers may write a phone number in it.
- **How the dealer reaches the farmer:** an answer cannot be written in the app. The form says so, and asks the farmer to
  write how to reach them. It also says that the dealer sees the contact details shared in the profile.
- Nothing is paid in the app.
