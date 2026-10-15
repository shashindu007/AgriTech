# Module map

AgriTech Connect is a **modular monolith**: one Spring Boot application, one deployment, one database,
split inside into modules with strict boundaries (Spring Modulith). Each module could later become its
own service, but today it is just a Java package.

> This module list is derived from the Product Backlog v1.1 epics. If Architecture Design v2.0 lists
> different module names, align this file and the `package-info.java` files with it in one PR.

## Modules

| Module         | Epic(s)   | Stories                                   | Main owner(s)                     | May depend on |
|----------------|-----------|-------------------------------------------|-----------------------------------|---------------|
| `shared`       | -         | 097 audit, 098 master lists, 101 uploads  | Winuka, Gayash                    | nothing (open module, everyone may use it) |
| `identity`     | E1        | 001-009                                   | Winuka                            | shared |
| `farm`         | E2        | 010-015                                   | Winuka                            | shared, identity |
| `crop`         | E3 (+036) | 016-025, 036                              | Gayash, Kalshan                   | shared, identity, farm, notification |
| `finance`      | E4        | 026-030 (+072 listener)                   | Winuka                            | shared, identity, farm, crop, marketplace events |
| `weather`      | E5        | 031-035, 037, 038                         | Kalshan                           | shared, identity, farm, crop, notification |
| `guidance`     | E6        | 039-046, 116                              | Kalshan                           | shared, identity |
| `pricing`      | E7        | 047-053                                   | Kalshan                           | shared, identity, notification |
| `marketplace`  | E8, E9    | 054-076                                   | Gayash (+073 Kalshan, 075 Winuka) | shared, identity, farm, crop, notification |
| `inputs`       | E10       | 077-084                                   | Gayash, Winuka, Kalshan           | shared, identity, notification |
| `notification` | E11       | 085-089                                   | Winuka                            | shared, identity |
| `admin`        | E12       | 090-096                                   | Kalshan, Winuka                   | any module (nothing may depend on admin) |

Epic 13 (quality, security, reliability) is not a module: it applies to all of them.

The Work Plan says "10 modules + shared". This map uses 11 because otherwise two dependencies would
form cycles, which `ModularityTests` rejects:

- **finance** listens to "order completed" events from marketplace (ATC-072). Marketplace depends on
  crop and farm. If finance lived inside farm, farm -> marketplace -> farm would be a cycle.
- **admin** screens read from every module (statistics, moderation, verification). If they lived in
  identity, identity -> marketplace -> identity would be a cycle.

## Dependency direction

```
                admin                      (may use every module below)
                  |
               finance                     (listens to marketplace events)
                  |
   marketplace  weather  pricing  inputs  guidance
        \         |         |       |        |
         crop ----+         |       |        |
           |                |       |        |
         farm         notification -+        |
           |                |                |
        identity -----------+----------------+
           |
         shared
```
Dependencies only point down. A lower module never imports a higher one.

## Inside one module

```
lk/agritech/connect/marketplace/
├── package-info.java        @ApplicationModule: name + allowedDependencies
├── ListingApi.java          PUBLIC  - interface other modules may call
├── ListingSummary.java      PUBLIC  - DTO/record returned by the API
├── events/                  PUBLIC  - @NamedInterface("events")
│   └── OrderCompleted.java          record published when an order completes
└── internal/                PRIVATE - other modules cannot see this
    ├── domain/              JPA entities, value objects, business rules (Listing, Offer, Order)
    ├── repository/          Spring Data repositories
    ├── service/             application services, transactions, ListingApi implementation
    └── web/                 REST controllers + request/response DTOs (/api/v1/listings ...)
```

### Talking between modules
1. **Call the public API** when you need an answer now: `crop` calls `farm`'s `PlotApi` to check that a plot exists and belongs to the user.
2. **Publish an event** when something happened and others may react:
   marketplace publishes `OrderCompleted`, finance listens with `@ApplicationModuleListener`
   and creates the income entry. The marketplace module does not know finance exists.
3. **Never** share entities or repositories across modules, and never join another module's tables in SQL.
   Refer to other modules' records by ID (`UUID plotId`), not by a JPA relationship.

## Database
- One PostgreSQL + PostGIS database. Flyway migrations live in `backend/src/main/resources/db/migration`.
- All tables live in schema `agritech`, owned by `agritech_migrator` (Flyway). The application connects as
  `agritech_app` and can only read and write rows. See [infra/README.md](../../infra/README.md#database-users).
- Prefix table names with the module so ownership is clear: `farm_plot`, `crop_cycle`, `mkt_offer`.
- Migration file names: `V<yyyyMMddHHmm>__<module>_<what>.sql`, e.g. `V202610261400__farm_create_plot.sql`.
  A timestamp avoids two members picking the same version number on the same day.

## REST API conventions
- Base path `/api/v1/...`, plural nouns: `/api/v1/plots`, `/api/v1/listings/{id}/offers`.
- Admin endpoints under `/api/v1/admin/...`.
- One error format for every module (from `shared.error`).
- OpenAPI is generated from the code (springdoc). The frontend generates its TypeScript types from it into
  `frontend/src/api/generated` (ADR-006).
