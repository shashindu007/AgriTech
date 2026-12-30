# Naming rules

| Thing | Rule | Example |
|-------|------|---------|
| Java package | Module name first | `lk.agritech.connect.crops.internal.service` |
| Entity class | Singular form of the ER table | table `crop_cycles` -> `CropCycle` |
| Public module API | `<Module>Api` | `FarmsApi` |
| Event | Past tense, in the sending module's `events` package | `marketplace.events.OrderCompleted` |
| Request / response | `<Action><Thing>Request`, `<Thing>Response` | `CreatePlotRequest`, `PlotResponse` |
| URL | `/api/<module>/<things>` | `/api/farms/plots/12` |
| Database table and column | Exactly as in the ER diagram, `snake_case` | `produce_listings.quantity_available` |
| Flyway migration | `V<yyyyMMddHHmm>__<module>_<what>.sql` | `V202610261400__farms_create_plots.sql` |
| React component | `PascalCase` file name | `OfferTable.tsx` |
| Frontend feature folder | Same name as the backend module | `features/marketplace` |
| Translation key | `<feature>:<page>.<item>` | `marketplace:compare.acceptButton` |
| CSS variable | Only the names in `tokens.css` | `var(--color-primary)` |
| Branch for a story | `feature/ATC-<id>-<short-name>` | `feature/ATC-066-accept-offer` |
| Branch for a bug fix | `fix/ATC-<id>-<short-name>` | `fix/ATC-061-double-accept` |
| Branch for setup work | `chore/<short-name>` | `chore/openapi-setup` |
| Branch for documents | `docs/<short-name>` | `docs/runbook` |
| Commit for a story | `ATC-<id>: <what changed, present tense>` | `ATC-047: add price list API` |
| Commit for setup work | `chore: <what changed>` | `chore: add springdoc OpenAPI` |

Migration timestamps: use the time you create the file, so two people never pick the same version.
See [README.md](README.md#open-decisions) row 7 for why this format is kept.

Before you merge, your migration must be **newer than the newest one on `main`**. If a newer one was merged
first, give yours a new time. Flyway only goes forward: a server that already ran the newer one refuses
to start with an older one.
