# Products of agro-dealers (ATC-078, ATC-084)

Module `inputshop`, owner Gayash. A dealer lists supplies on **My products** (`/my-products`). An administrator
checks every product on **Dealer products** (`/admin/products`) before farmers see it.

| Endpoint | Who | What |
|----------|-----|------|
| `GET /api/inputshop/product-categories` | dealer | the permitted categories |
| `GET /api/inputshop/products/mine` | dealer | the own products in every status, the newest first |
| `POST /api/inputshop/products` | verified dealer | adds a product, always `PENDING_REVIEW` |
| `PUT /api/inputshop/products/{id}` | verified dealer | changes an own product; needs the `version` the dealer saw |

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
- **Package:** a unit of weight, volume or pieces, never an area. The price is for one package, in rupees.
- **Photos:** at most 3, uploaded as `PRODUCT_PHOTO` ([uploads.md](uploads.md)).

## Review by an administrator (ATC-084)

| Endpoint | What |
|----------|------|
| `GET /api/admin/products?page=0` | waiting products, 10 per page, the longest waiting first |
| `POST /api/admin/products/{id}/approve` | needs `version`; the product is `ACTIVE` then |
| `POST /api/admin/products/{id}/reject` | needs `version` and `reason`; the product is `REJECTED` then |

- The endpoints are in `admin`. The rules are in `inputshop` (`ProductReviewApi`), which does not check who is asking.
- **409** when the product does not wait any more, when the dealer changed it after the administrator opened the page
  (the `version` is old), or when it is the administrator's own product.
- The status, the audit row (`PRODUCT_APPROVED`, `PRODUCT_REJECTED`) and the `MODERATION` notification are saved in one
  transaction. The reason is kept in the audit history and the notification: the ER diagram has no column for it.
- A dealer who is not verified now has no business name on the page, and a warning is shown. The product can be decided
  anyway, because farmers see only products of verified dealers.

## For the next stories

- ATC-080 and ATC-081 show only `ACTIVE` products of dealers who are verified now. `dealer_id` is the user ID.
- `product_crop_suitability` (ER diagram) has no table yet. It comes with the search by crop (ATC-080).
