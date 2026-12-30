# docs

| Folder / file          | What goes here                                                                 |
|------------------------|--------------------------------------------------------------------------------|
| `requirements/`        | Project Proposal, Product Backlog v1.1, Development Work Plan v1.2, Architecture Design v2.0 (PDF) |
| `architecture/`        | Module map and diagrams. Generated module diagrams: run the backend tests, then see `backend/target/spring-modulith-docs` |
| `adr/`                 | Architecture Decision Records. Keep the numbers used in Architecture Design v2.0 (for example ADR-006 generated API types, ADR-008 hosting) |
| `release-notes/`        | What is in a release, its settings and known limits                            |
| `rules/`               | Team rules: backend, API, naming, frontend, UI design, Definition of Done      |
| `monitoring/`          | How we watch the live system: error tracking (Sentry), metrics (Prometheus + Grafana), logs (Loki + Alloy) |
| `runbook/`             | How to deploy, restart, read logs, restore a backup, rotate secrets (written Mon 26 Oct) |
| `ai-prompts.md`        | Shared AI prompt template (Work Plan 8.2)                                       |
| `accessibility.md`      | Text size, contrast, keyboard, headings and error messages, and how they are checked |
| `accounts.md`           | Sign-in, sessions, roles, who may open what, and how to make the first administrator |
| `notifications.md`      | How a module tells a user something, and what is connected |
| `moderation.md`         | Reports of users, and how administrators warn, hide a listing or suspend an account  |
| `audit.md`              | Audit history: how a module records a change, and which changes are recorded |
| `crop-photos.md`       | Photos of crops, farm work and harvests: limits, endpoints, who sees them |
| `dealer-products.md`    | Products of agro-dealers: permitted categories, statuses, review, verified crops, search for farmers |
| `finance.md`            | Farm finance: expense totals from the `crop_cycle_summary` view, the finance endpoints |
| `guidance.md`           | Farming guidance: who writes, reviews and publishes it, and the steps |
| `dealer-orders.md`      | Orders and enquiries of farmers to agro-dealers: statuses, who sees what, messages, and what ATC-082 builds on |
| `input-marketplace.md`   | Shops of input dealers: what is public, who sees it, and what the next stories build on |
| `outside-services.md`   | What users see when weather, map, photos or email do not work, and how a page keeps old data |
| `performance.md`        | Targets for speed, the last results, the load test, and how to find a slow query |
| `price-alerts.md`       | Price alerts of farmers: the rules, how a new price is checked, the endpoints |
| `security.md`           | Security checklist: what is checked and how, the limits on requests, the browser headers, what is open |
| `testing.md`           | How to write backend tests (`@IntegrationTest`, `@ModuleTest`, coverage report) and run the browser tests |
| `uploads.md`           | Photo uploads: what is checked, how a module uses them, the R2 buckets |
| `weather.md`           | Weather forecast: caching, what is in Valkey, Open-Meteo terms                 |
| `statistics.md`         | What each number on the platform statistics page counts, and how to add one          |
