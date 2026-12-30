# Input marketplace

Module `inputshop`, stories ATC-077 to ATC-084. Built so far: the shop of a dealer (ATC-077, owner Winuka).

## The shop of a dealer

A business gets the role DEALER when an administrator approves its application (ATC-006). The dealer then opens **My shop** (`/shop`) and writes the address, a phone number for customers, the opening hours, a few
words and the place on the map. Everybody who is signed in sees it at `/shops/{dealerId}`.

| Endpoint | Who | What |
|----------|-----|------|
| `GET /api/inputshop/dealer-profile` | dealer | the own shop; `shop` is null until it is saved |
| `PUT /api/inputshop/dealer-profile` | dealer | saves it, the first time and later |
| `GET /api/inputshop/dealers/{id}` | everybody signed in | the shop of an approved dealer, or 404 |

- **What an administrator checked stays in `accounts`:** the business name, the district and the approval. The shop asks
  `AccountsApi.findApprovedDealer` each time and never copies them.
- The shop is hidden (404) while the dealer is not approved or is suspended. The answer does not say why.
- Everything in `dealer_shops` is public. The registration number, the email address and the phone number of the
  application are never in an answer. The form asks for a phone number of its own.

## Orders

What a dealer does with the orders and enquiries of farmers is in [dealer-orders.md](dealer-orders.md) (ATC-083).

## For the next stories

- A product (ATC-078) belongs to `users.id` of the dealer, the same ID as in `/shops/{dealerId}`.
- The search of farm supplies (ATC-080) is in [dealer-products.md](dealer-products.md#search-for-farmers-atc-080). It shows
  only products of dealers that `findApprovedDealers` knows, and links to `/shops/{dealerId}`.
