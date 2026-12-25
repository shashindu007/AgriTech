# Module map

AgriTech Connect is a **modular monolith**: one Spring Boot application, one deployment, one database,
split inside into modules with strict boundaries (Spring Modulith). Each module could later become its
own service, but today it is just a Java package.

> Module names follow Architecture Design v2.0, except that `finance` stays a separate module
> (decided 18 Oct 2026, see [Open decisions](../rules/README.md#open-decisions), rows 1 to 4).

## Modules

| Module          | Epic(s)   | Stories                                   | Main owner(s)                     | May depend on |
|-----------------|-----------|-------------------------------------------|-----------------------------------|---------------|
| `shared`        | -         | 097 audit, 098 master lists, 101 uploads  | Winuka, Gayash                    | nothing (open module, everyone may use it) |
| `accounts`      | E1        | 001-009                                   | Winuka                            | shared |
| `farms`         | E2        | 010-015                                   | Winuka                            | shared, accounts |
| `crops`         | E3 (+036) | 016-025, 036                              | Gayash, Kalshan                   | shared, accounts, farms, notifications |
| `finance`       | E4        | 026-030 (+072 listener)                   | Winuka                            | shared, accounts, farms, crops, marketplace events |
| `weather`       | E5        | 031-035, 037, 038                         | Kalshan                           | shared, accounts, farms, crops, notifications |
| `guidance`      | E6        | 039-046, 116                              | Kalshan                           | shared, accounts |
| `prices`        | E7        | 047-053                                   | Kalshan                           | shared, accounts, notifications |
| `marketplace`   | E8, E9    | 054-076                                   | Gayash (+073 Kalshan, 075 Winuka) | shared, accounts, farms, crops, notifications |
| `inputshop`     | E10       | 077-084                                   | Gayash, Winuka, Kalshan           | shared, accounts, notifications |
| `notifications` | E11       | 085-089                                   | Winuka                            | shared, accounts, accounts events |
| `admin`         | E12       | 090-096                                   | Kalshan, Winuka                   | any module (nothing may depend on admin) |

Epic 13 (quality, security, reliability) is not a module: it applies to all of them.

The Work Plan says "10 modules + shared". This map uses 11 because otherwise two dependencies would
form cycles, which `ModularityTests` rejects:

- **finance** listens to "order completed" events from marketplace (ATC-072). Marketplace depends on
  crops and farms. If finance lived inside crops or farms, crops -> marketplace -> crops would be a cycle.
- **admin** screens read from every module (statistics, moderation, verification). If they lived in
  accounts, accounts -> marketplace -> accounts would be a cycle.

## Dependency direction

```
                 admin                       (may use every module below)
                   |
                finance                      (listens to marketplace events)
                   |
   marketplace  weather  prices  inputshop  guidance
        \          |        |        |          |
         crops ----+        |        |          |
           |                |        |          |
         farms        notifications -+          |
           |                |                   |
        accounts -----------+-------------------+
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
    └── web/                 REST controllers + request/response DTOs (/api/marketplace/listings ...)
```

### Talking between modules
1. **Call the public API** when you need an answer now: `crops` calls `farms`'s `PlotApi` to check that a plot exists and belongs to the user.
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
- Migration file names: `V<yyyyMMddHHmm>__<module>_<what>.sql`, e.g. `V202610261400__farms_create_plot.sql`.
  A timestamp avoids two members picking the same version number on the same day.

## REST API conventions
- Pattern `/api/<module>/<things>`, plural nouns, no version: `/api/farms/plots`,
  `/api/marketplace/listings/{id}/offers`. Full rules: [docs/rules/api.md](../rules/api.md).
- Admin endpoints under `/api/admin/...`.
- One error format for every module (from `shared.error`).
- OpenAPI is generated from the code (springdoc). The frontend generates its TypeScript types from it into
  `frontend/src/api/generated` (ADR-006).
