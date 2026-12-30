# Products of agro-dealers (ATC-078)

Module `inputshop`, owner Gayash. A dealer lists supplies on **My products** (`/my-products`). An administrator
checks every product before farmers see it (ATC-084, not built yet).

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

## For the next stories

- ATC-084 sets `status`, `reviewed_by` and `reviewed_at`, tells the dealer the reason and writes the audit history.
- ATC-080 and ATC-081 show only `ACTIVE` products of dealers who are verified now. `dealer_id` is the user ID.
- `product_crop_suitability` (ER diagram) has no table yet. It comes with the search by crop (ATC-080).
