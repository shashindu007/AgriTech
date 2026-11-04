# Backend rules

Java 25, Spring Boot 4.1, Spring Modulith 2.1, Spring Security, Spring Data JPA, Flyway, MapStruct, JobRunr,
springdoc-openapi 3.x. PostgreSQL + PostGIS. Valkey for cache and rate limits. Build with Maven (`backend/mvnw`).

## Modules

One Spring Boot application (package `lk.agritech.connect`), split into modules that match the ER diagram.
A module writes only its own tables.

| Module | ER area | Tables it owns | Release |
|--------|---------|----------------|---------|
| `shared` | 01, 02, 09 | districts, units, files, audit_logs, job_runs | R1 |
| `accounts` | 01 | users, roles, user_roles, farmer_profiles, buyer_profiles, dealer_profiles, officer_profiles, verification_requests, verification_request_files, sessions, verification_codes | R1 |
| `farms` | 02 | farms, plots, plot_changes | R1 |
| `crops` | 03 | crops, crop_varieties, quality_grades, crop_cycles, crop_stage_changes, farm_activities, input_usages, expenses, harvests, record_photos, farm_reminders + view `crop_cycle_summary` | R1 |
| `finance` | 03 | farm_income | R1 |
| `weather` | 04 | weather_forecasts, weather_warnings, weather_warning_districts, weather_alert_rules, weather_alerts | R1 |
| `guidance` | 05 | guidance_articles, guidance_article_districts, announcements | R1 basic, R2 officer tools |
| `prices` | 06 | price_sources, markets, price_imports, market_prices, price_alerts | R1 (alerts R2) |
| `marketplace` | 07 | produce_listings, listing_photos, offers, offer_revisions, orders, order_status_history | R1 |
| `inputshop` | 08 | product_categories, input_products, product_photos, product_crop_suitability, input_orders, input_order_items | R2 |
| `notifications` | 09 | notifications, notification_deliveries, notification_preferences, push_subscriptions | R1 in-app, R2 email/push |
| `admin` | 09 | reports, moderation_actions | R1 |

`finance` is a separate module, not part of `crops` (see [README.md](README.md#open-decisions), row 2).

## Inside one module

```
marketplace/
  package-info.java        marks the module
  MarketplaceApi.java      PUBLIC: what other modules may ask
  ListingSummary.java      PUBLIC: simple Java record
  internal/                PRIVATE: no other module may use anything below
    web/                   REST controllers; request/response records in web/dto/
    service/               use cases and transactions
    domain/                JPA entities, enums, business rules
    repository/            Spring Data repositories
    mapper/                MapStruct mappers (entity -> response)
    job/                   JobRunr background jobs
```

- Calls go one way: `web` -> `service` -> `domain` / `repository`.
- Controllers return response records, never entities.

## How modules talk
- **Ask:** call another module's public interface, for example `FarmsApi.findPlot(plotId)`.
- **Tell:** publish an event (Spring Modulith outbox: the event is saved in the same transaction as the change).
  Each event lives in the `events` package of the module that sends it, for example
  `marketplace/events/OrderCompleted.java`. Other modules may use only that package, never `internal`.

| Event | Sent by | Listeners |
|-------|---------|-----------|
| `OfferSubmitted`, `OfferUpdated`, `OfferWithdrawn` | marketplace | notifications |
| `OfferAccepted`, `OfferRejected`, `OfferExpiring` | marketplace | notifications |
| `OrderStatusChanged` | marketplace | notifications |
| `OrderCompleted` | marketplace | finance, notifications |
| `ListingRemoved` | marketplace | notifications |
| `ReminderDue` | crops | notifications |
| `WeatherAlertRaised` | weather | notifications |
| `PriceAlertTriggered` | prices | notifications |
| `VerificationDecided` | accounts | notifications |

The Spring Modulith test fails the build when:
1. modules depend on each other in a circle (for example, `crops` must never ask `marketplace`);
2. a module uses another module's `internal` classes;
3. a module writes another module's tables (ask its API or send an event instead);
4. anything asks `notifications` or `admin` (they are at the top).

## Database
- Tables and columns follow the ER diagram exactly.
- Change the schema only with new Flyway SQL files in `backend/src/main/resources/db/migration`.
  Never edit a migration that is on `main`; add a new file to fix it. Hibernate runs with `ddl-auto=validate`.
- **Every migration must also work with the previous app version** (expand, then contract). A failed
  deploy goes back to the previous image, but the migration stays applied
  ([runbook/deploy.md](../runbook/deploy.md)). So, in one release only *add*: new tables, new nullable
  columns (or with a default), new indexes. Remove or rename in a *later* release, once no running
  version uses the old name. To rename `a` to `b`: release 1 adds `b` and writes both; release 2 reads
  `b` only; release 3 drops `a`. Never drop, rename or tighten (`NOT NULL`, new `CHECK`) a column that
  the previous version still writes.
- Money is `numeric(12,2)` in rupees. Quantities are `numeric(12,3)`. IDs are `bigint` identity columns.
- Plot area is always also stored as `plots.area_sq_m`.
- Profit is the view `crop_cycle_summary`, never a stored number.
- Two database users: the migration user owns the tables; the app user reads and writes rows and has
  no `UPDATE` or `DELETE` on `audit_logs` (insert-only).
- Rules the database enforces (ER diagram): email or phone on `users`; `quantity_available >= 0`;
  unique `orders.offer_id`; `quantity_committed <= quantity - loss_quantity` on `harvests`;
  unique keys on `market_prices` and `weather_forecasts`; unique `farm_income.order_id`;
  uploads hidden until `files.scan_status = CLEAN`.

## Key flows
- **Accept an offer (ATC-061, ATC-066):** one transaction. Lock the listing row (`SELECT ... FOR UPDATE`),
  check `quantity_available >= offer.quantity`, subtract it, mark the offer `ACCEPTED`, create the order,
  save the `OfferAccepted` event, commit. If there is not enough quantity, roll back. Never allow double-selling.
- **Order completed (ATC-072):** marketplace saves the status and `OrderCompleted`; finance listens and inserts
  the `farm_income` row. Unique `order_id` means income is never added twice.
- **Sign in (ATC-002):** JWT access token for 15 minutes, kept in browser memory only. Refresh token in an
  HttpOnly cookie. Only token hashes are stored in `sessions`. Reusing an old refresh token ends all of
  that user's sessions. Bucket4j + Valkey limit sign-in and reset attempts.
- **Weather (ATC-031 to 038):** one Open-Meteo fetch per `weather_grid_key`, not per plot.
- **Prices (ATC-047 to 053):** Release 1 is admin upload or typed entry; automatic HARTI import only
  after the reuse terms are confirmed.

## Security
- Every endpoint checks the role and the owner on the server (ATC-009, ATC-100).
- A farmer sees and changes only their own farms, plots and crops.
- Uploads: allowed types and sizes only; images are re-encoded (removes GPS data); private files have no public link (ATC-101).
- Audit: offers, orders, price corrections, verifications, moderation and role changes write to `audit_logs`
  (who, when, before, after).

## Tests
- JUnit 5 + Mockito for business rules.
- Testcontainers with a real PostGIS database. Never H2.
- The Spring Modulith boundary test runs in every build.
- JaCoCo: at least 75 % coverage per module.
- Before pushing: `./mvnw spring-javaformat:apply` and `./mvnw verify`.
- How to write them (`@IntegrationTest`, `@ModuleTest`, coverage report): [docs/testing.md](../testing.md).
