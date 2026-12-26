# Audit history

Owner: Winuka. Story ATC-097, parts 1 and 2. The table `audit_logs` keeps who changed what, when,
why, before and after. The application can add and read rows, but the database refuses to change or
delete them. The searchable page for administrators comes with part 3.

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
| accounts | `USER_ROLES_CHANGED`, `VERIFICATION_APPROVED`, `VERIFICATION_REJECTED`, `VERIFICATION_REMOVED` |
| farms | `PLOT_CHANGED`, `PLOT_ARCHIVED` |
| guidance | `GUIDANCE_PUBLISHED`, `GUIDANCE_SENT_BACK`, `GUIDANCE_CORRECTED`, `GUIDANCE_ARCHIVED`, `ANNOUNCEMENT_PUBLISHED`, `ANNOUNCEMENT_CORRECTED`, `ANNOUNCEMENT_ENDED` |
| prices | `PRICE_CORRECTED` |
| weather | `WEATHER_WARNING_ADDED`, `WEATHER_WARNING_CORRECTED`, `WEATHER_WARNING_ENDED` |

Still to connect by their stories: moderation, offers and orders.

## In tests

Rows of one test stay for the next one, so read the history of one record with
`new AuditTestRows(jdbc).of("plots", plotId)`.
