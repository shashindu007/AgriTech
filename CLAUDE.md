# AgriTech Connect

Marketplace and farm records for farmers, buyers, agro-dealers and officers in Sri Lanka.
One Spring Boot server (Java 25, Spring Modulith, PostgreSQL + PostGIS) in `backend/` and one React +
TypeScript website in `frontend/`.

## Read first

- Team rules: `docs/rules/README.md` (backend, API, naming, frontend, UI design)
- Branches, commits, pull requests: `CONTRIBUTING.md`
- How to test: `docs/testing.md`. One guide per topic in `docs/`, for example `docs/accounts.md`

## Rules that are easy to miss

- A module uses only the root package and `events` of another module, never its `internal` package.
- Check permissions on the server. Another user's record is 404. Never send who a farmer is to buyers.
- Database changes only as a new Flyway file; never edit a merged one.
- Visible text goes into `en`, `si` and `ta` (`frontend/src/i18n/locales`), with the same keys.
- Only made-up people and values in tests. Never invent prices, doses or weather.
- `frontend/src/api/generated/` comes from the server. Do not edit or commit it.
- Update the guide in `docs/` in the same pull request as the code.

## Light checks (little memory, no Docker)

```bash
cd backend && MAVEN_OPTS=-Xmx640m ./mvnw -o test -Dtest='ModularityTests,RoleTests'
cd frontend && npx vitest run --maxWorkers=1 FarmerProfile
```

Tests with `@IntegrationTest` or `@ModuleTest` need Docker; CI runs them on every pull request.
Say which tests ran and which did not.

## Commits

`ATC-047: add price list API`: story ID first, one short line in simple English.
