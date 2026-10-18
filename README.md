# AgriTech Connect

Smart Farm Management & Agricultural Trading Platform for the Sri Lankan agriculture sector.
It helps farmers manage their farms and crops, check weather and reference market prices, and sell their
harvest directly to buyers through transparent offers. It also connects farmers with verified agro-dealers.

**Team:** Winuka, Kalshan, Gayash. **Plan:** Thu 15 Oct 2026 to Tue 12 Jan 2027 (Development Work Plan v1.2).

## Tech stack
| Layer     | Technology |
|-----------|------------|
| Frontend  | React + TypeScript + Vite, TanStack Query, React Hook Form + Zod, react-i18next (si / en / ta), Leaflet + OpenStreetMap |
| Backend   | Java 25 (LTS), Spring Boot 4.1, Spring Modulith 2.1 (modular monolith), Spring Security, Spring Data JPA |
| Data      | PostgreSQL + PostGIS, Flyway migrations, Valkey (rate limits, cache) |
| Hosting   | Cloudflare Pages (website), Oracle Cloud Always Free VM (server + DB), Cloudflare R2 (files, backups) |
| CI/CD     | GitHub Actions, GitHub Container Registry |

## Repository layout
```
AgriTech/
├── backend/                Spring Boot modular monolith (one app, many modules)
│   ├── src/main/java/lk/agritech/connect/
│   │   ├── AgritechConnectApplication.java
│   │   ├── shared/         shared kernel: security, errors, audit, file storage, master data, mail
│   │   ├── identity/       accounts, roles, profiles, verification requests   (Epic 1)
│   │   ├── farm/           farms, plots, area and units                       (Epic 2)
│   │   ├── crop/           crop cycles, activities, harvest, reminders        (Epic 3)
│   │   ├── finance/        costs, income, summaries                           (Epic 4)
│   │   ├── weather/        forecasts, alerts, warnings                        (Epic 5)
│   │   ├── guidance/       farming guidance and officer content               (Epic 6)
│   │   ├── pricing/        reference market prices                            (Epic 7)
│   │   ├── marketplace/    produce listings, offers, orders                   (Epics 8, 9)
│   │   ├── inputs/         agro-dealer input marketplace                      (Epic 10, R2)
│   │   ├── notification/   notification centre, email, web-push               (Epic 11)
│   │   └── admin/          verification queues, moderation, statistics        (Epic 12)
│   ├── src/main/resources/db/migration/   Flyway SQL migrations
│   └── src/test/java/...   tests, incl. ModularityTests (module boundary check)
├── frontend/               React + TypeScript + Vite web app (mobile first)
│   ├── src/app/            app shell, router, providers
│   ├── src/features/<module>/  pages, components, hooks, api per feature (mirrors backend modules)
│   ├── src/components/     shared UI: ui, form, layout, map
│   ├── src/api/generated/  TypeScript types generated from the backend OpenAPI
│   ├── src/i18n/locales/   en, si, ta translation files
│   └── functions/api/      Cloudflare Pages Function that forwards /api to the server
├── infra/                  docker compose, Caddy, monitoring, deploy/backup scripts
├── docs/                   requirements, architecture, ADRs, runbook, AI prompt template
└── .github/                PR template, issue templates, CI workflows
```
Each backend module has the same layout inside: the public API at the module root, `events/` for events
other modules may listen to, and `internal/` (domain, repository, service, web), which no other module may use.
See [docs/architecture/module-map.md](docs/architecture/module-map.md).

## Getting started
Prerequisites: JDK 25, Node.js 24, Docker Desktop, Git.

```bash
# Backend: run all tests (needs Docker for the PostGIS / Valkey test containers)
cd backend
./mvnw test                     # Windows PowerShell: .\mvnw.cmd test

# Local database + cache (PostGIS, Valkey) - see infra/README.md
cp ../infra/docker/.env.example ../infra/docker/.env     # once; change the passwords
docker compose -f ../infra/docker/compose.local.yaml up -d --wait

# Backend: run the app (Flyway creates the tables on startup)
./mvnw spring-boot:run          # or ./mvnw spring-boot:test-run for throw-away containers

# Frontend
cd frontend
npm install
npm run dev                     # http://localhost:5173 (sends /api to the backend on 8080)
```

Or run the whole app in Docker, without Java or Node on your computer (from the repository root,
after creating `infra/docker/.env` as above):
```bash
docker compose -f infra/docker/compose.local.yaml --profile app up -d --build --wait   # http://localhost:3000
```
Details: [infra/README.md](infra/README.md#run-the-whole-app-in-docker).

## How we work
Branches, commits, pull requests and the daily routine: [CONTRIBUTING.md](CONTRIBUTING.md).
