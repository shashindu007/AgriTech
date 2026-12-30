# Audit history

Owner: Winuka. Story ATC-097. The table `audit_logs` keeps who changed what, when, why, before and
after. The application can add and read rows, but the database refuses to change or delete them.
Administrators search it on the page **Audit history** (`/admin/audit-logs`).

## Record a change

```java
auditLog.record(new AuditEntry(adminId, "LISTING_HIDDEN", "produce_listings", listingId, reason,
        Map.of("status", oldStatus), Map.of("status", newStatus)));
```

- Call it **inside the transaction that saves the change**. When the audit row cannot be saved, the
  change is undone too. Without a transaction it throws an exception.
- Keep all calls of a module in one class, as `PriceAuditTrail` does.
- Never rename an action: old rows keep the old name.
- **These rows can never be deleted.** Leave out passwords, tokens, phone numbers and farm
  locations. For a plot, the history says only that the location changed.
- `actorId` is null when the system made the change.

## What is recorded

| Module | Actions |
|--------|---------|
| accounts | `USER_ROLES_CHANGED`, `VERIFICATION_APPROVED`, `VERIFICATION_REJECTED`, `VERIFICATION_REMOVED`, `USER_SUSPENDED`, `USER_SUSPENSION_LIFTED` |
| admin | `USER_WARNED`, `REPORTS_DISMISSED`, `REPORTS_ALREADY_HANDLED` |
| farms | `PLOT_CHANGED`, `PLOT_ARCHIVED` |
| guidance | `GUIDANCE_PUBLISHED`, `GUIDANCE_SENT_BACK`, `GUIDANCE_CORRECTED`, `GUIDANCE_ARCHIVED`, `ANNOUNCEMENT_PUBLISHED`, `ANNOUNCEMENT_CORRECTED`, `ANNOUNCEMENT_ENDED` |
| inputshop | `PRODUCT_APPROVED`, `PRODUCT_REJECTED`, `INPUT_ORDER_PLACED`, `INPUT_ORDER_STATUS_CHANGED` |
| marketplace: listings | `LISTING_HIDDEN`, `LISTING_SHOWN_AGAIN`, `LISTING_REMOVED` |
| marketplace: offers | `OFFER_SENT`, `OFFER_CHANGED`, `OFFER_WITHDRAWN`, `OFFER_ACCEPTED`, `OFFER_REJECTED`, `OFFER_EXPIRED`, `OFFER_ENDED` |
| marketplace: orders | `ORDER_CREATED`, `ORDER_DATE_SUGGESTED`, `ORDER_DATE_CONFIRMED`, `ORDER_QUANTITY_ENTERED`, `ORDER_COMPLETED`, `ORDER_CANCELLED` |
| prices | `PRICE_CORRECTED` |
| weather | `WEATHER_WARNING_ADDED`, `WEATHER_WARNING_CORRECTED`, `WEATHER_WARNING_ENDED` |

### Offers and orders (ATC-075)

`MarketplaceAuditTrail` records them in the transaction of the change, so a step that is refused
leaves no row.

- `OFFER_EXPIRED` and `OFFER_ENDED` have no user: the system closed the offer. `because` says why it
  ended: `LISTING_REMOVED`, `FARMER_SUSPENDED` or `BUYER_SUSPENDED`.
- **What people write is never copied**: not the notes of an offer (only `NONE`, `GIVEN` or
  `CHANGED`), and not the reason of a cancelled order. It may hold a phone number or an address. Both
  sides still see it in the offer and the order.
- Changes from before this story were not recorded and cannot be added later.

## Read the history

`AuditHistory` (in `shared.audit`) is the only way to read the rows. Any module may use it, but it
must check first that the user may see the record.

```java
auditHistory.of("plots", plotId);                       // one record, the oldest change first
auditHistory.search(new AuditSearch(action, entity, entityId, actorId, from, to), 20, 0);
auditHistory.count(search);                              // for the number of pages
```

Every filter of `AuditSearch` may be null. `from` and `to` are days in Sri Lanka, and both count.

## The audit page

`GET /api/admin/audit-logs` (administrators only) returns pages of 20 rows, the newest first, with
the name of the user who made the change. It can filter by action, table, record ID, user ID and
days (`from`, `to` as yyyy-mm-dd). `GET /api/admin/audit-logs/filter-options` lists the actions and
tables that have at least one row. The page keeps the search in its address, so a shared link shows
the same rows.

### One offer or order

The page **Offer and order history** (`/admin/trades`) shows an offer and the order it became in one
list, the oldest change first, in plain words. It reads `GET /api/admin/offers/{id}/history` or
`GET /api/admin/orders/{id}/history`; both give the same answer for the same sale. Rows of the tables
`offers` and `orders` on the audit page link to it.

A new action needs a label under `auditLog.actions` in `admin.json` (en, si, ta). Until it has one,
the page shows the action's code.

## In tests

Rows of one test stay for the next one, so read the history of one record with
`new AuditTestRows(jdbc).of("plots", plotId)`.
