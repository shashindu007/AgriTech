# Products of agro-dealers (ATC-078 to ATC-081, ATC-084)

Module `inputshop`, owner Gayash. A dealer lists supplies on **My products** (`/my-products`). An administrator
checks every product on **Dealer products** (`/admin/products`) before farmers see it.

| Endpoint | Who | What |
|----------|-----|------|
| `GET /api/inputshop/product-categories` | dealer | the permitted categories |
| `GET /api/inputshop/products/mine` | dealer | the own products in every status, the newest first |
| `POST /api/inputshop/products` | verified dealer | adds a product, always `PENDING_REVIEW` |
| `PUT /api/inputshop/products/{id}` | verified dealer | changes an own product; needs the `version` the dealer saw |
| `PUT /api/inputshop/products/{id}/stock-and-price` | verified dealer | changes only the price and stock (ATC-079); needs the `version` too |

## Rules

- **Only verified dealers.** The server asks `AccountsApi.findVerified` at every save. The role in the token is not
  enough, because it stays for some minutes after an approval is taken back.
- **Only permitted categories:** seeds, fertilizer, growing media, tools and irrigation items, as in the backlog. Every
  other category is refused. A new one needs a decision of the team and a migration. Pesticides are not in the list,
  because the documents do not say if they are permitted.
- **Status after a change by the dealer:**

  | Now | Price or stock changed | Anything else changed |
  |-----|------------------------|-----------------------|
  | `ACTIVE` | stays `ACTIVE` | `PENDING_REVIEW` |
  | `PENDING_REVIEW`, `REJECTED` | `PENDING_REVIEW` | `PENDING_REVIEW` |
  | `HIDDEN` | `HIDDEN` | `HIDDEN` |

- **Stock:** the dealer chooses in stock, low or out. `OUT` always means 0 packages, also in the database.
- **A new price or stock** counts at once for an approved product, without a new review. It does not change orders that
  were placed: the price is copied into the order (`input_order_items.unit_price_lkr`).
- **Out of stock:** farmers still find the product, marked as out of stock, but cannot order it (ATC-082).
- **Package:** a unit of weight, volume or pieces, never an area. The price is for one package, in rupees.
- **Photos:** at most 3, uploaded as `PRODUCT_PHOTO` ([uploads.md](uploads.md)).

## Review by an administrator (ATC-084)

| Endpoint | What |
|----------|------|
| `GET /api/admin/products?page=0` | waiting products, 10 per page, the longest waiting first |
| `POST /api/admin/products/{id}/approve` | needs `version`; the product is `ACTIVE` then. Can have `cropIds` and `cropSource` |
| `POST /api/admin/products/{id}/reject` | needs `version` and `reason`; the product is `REJECTED` then |

- The endpoints are in `admin`. The rules are in `inputshop` (`ProductReviewApi`), which does not check who is asking.
- **409** when the product does not wait any more, when the dealer changed it after the administrator opened the page
  (the `version` is old), or when it is the administrator's own product.
- The status, the audit row (`PRODUCT_APPROVED`, `PRODUCT_REJECTED`) and the `MODERATION` notification are saved in one
  transaction. The reason is kept in the audit history and the notification: the ER diagram has no column for it.
- A dealer who is not verified now has no business name on the page, and a warning is shown. The product can be decided
  anyway, because farmers see only products of verified dealers.

## Which crops a product suits (ATC-080)

Farmers see crops only when they were verified. The dealer cannot enter them.

- The administrator chooses the crops in the approval, and writes where it is written (`cropSource`, for example
  "label of the product"). Choosing none is allowed: then farmers see nothing about crops.
- **400** when crops are sent without a source, or a crop is not in the list of active crops.
- Table `product_crop_suitability`: one row for each crop, with the administrator and the source. The audit row
  `PRODUCT_APPROVED` keeps `cropIds` and `cropSource`.
- When the dealer changes anything except price or stock, the crops are taken away: they were checked for the product
  as it was. The administrator chooses them again in the next review.

## Search for farmers (ATC-080)

Page **Farm supplies** (`/supplies`), opened from Home. For farmers; administrators can see it too.

| Endpoint | What |
|----------|------|
| `GET /api/inputshop/products` | the products that match every filter, 20 per page |
| `GET /api/inputshop/products/filter-options` | the categories, crops and districts that have a product now |

| Filter | Meaning |
|--------|---------|
| `categoryId` | only this category |
| `cropId` | only products an administrator checked for this crop |
| `districtId` | the district of the dealer, as an administrator approved it |
| `minPrice`, `maxPrice` | rupees for **one package**. Package sizes differ, so this does not compare prices per kilogram |
| `inStock=true` | leaves out what is out of stock |

- Only `ACTIVE` products of dealers who are verified and not suspended **now** (`AccountsApi.findApprovedDealers`, asked
  at every search).
- What is out of stock comes last, then the last approved product comes first.
- The answer has the stock status, but not the number of packages. That is only for the dealer.
- The name of the dealer leads to `/shops/{dealerId}` only when the dealer has saved a shop.
- The filters are in the page address, so a link can be shared.

## Details of a product (ATC-081)

Page `/supplies/{id}`, opened from the search. `GET /api/inputshop/products/{id}` is for farmers and administrators.

- It has the same product as the search, plus links to all photos and the public details of the shop (`shop` is null
  until the dealer saves one). The number of packages is not in the answer.
- The same rule as the search says what farmers can see. Everything else is **404**, and the answer does not say why.
- **Safety notice:** `SafetyNotice` is on every product, whatever its category: suitability and use must follow official
  recommendations and the product label. The text is in `inputshop.json` (`safety`). Do not hide it behind a button.
