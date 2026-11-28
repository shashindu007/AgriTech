# ADR-006: Generate frontend API types from OpenAPI

- **Status:** Proposed
- **Date:** 2026-10-17
- **Deciders:** Winuka, Kalshan, Gayash

## Context
The website and the server must agree on every request and response: URLs, field names, types and
which fields are optional. If the frontend types are written by hand, they slowly drift away from the
backend. The mistake then shows up only when a user opens the screen, not when we build the code.

## Decision
- The backend publishes its API description with **springdoc-openapi 3.1.1** at `/v3/api-docs`
  (Swagger UI at `/swagger-ui.html`).
- `OpenApiDocsTests` saves that description to `backend/target/openapi.json`, so no running server is needed.
- The frontend generates TypeScript types from it with **openapi-typescript 7.13.0**:
  `npm run generate:api` writes `frontend/src/api/generated/schema.d.ts`.
- Generated files are never edited by hand and are not committed (`.gitignore`), as in File Structure v2.0.
- openapi-typescript 7.13.0 asks for TypeScript 5, while the project uses TypeScript 6. An npm
  `overrides` entry in `package.json` lets it use the project's TypeScript. Remove it when a release
  supports TypeScript 6.

## Options considered
| Option | Pros | Cons |
|--------|------|------|
| Types written by hand | Nothing to set up | Drift from the backend; bugs found late |
| openapi-typescript (chosen) | Types only, no runtime code; small and popular; works with TanStack Query | Needs the TypeScript override for now |
| Full client generator (for example Orval or Hey API) | Also generates the fetch code and hooks | More generated code to learn and control; less freedom in our own API client |

## Consequences
- Easier: a backend change that breaks the frontend shows up as a TypeScript error during `npm run typecheck`.
- To generate types locally: run `./mvnw test -Dtest=OpenApiDocsTests` in `backend/`, then `npm run generate:api` in `frontend/`.
- Done (ATC-047, the first screen that imports these types): the frontend CI job runs `OpenApiDocsTests` in
  `backend/` and then `npm run generate:api`, before lint, type check and build. A backend change also runs
  the frontend job, so a breaking API change is caught in the same pull request.
- The local Docker website image (`frontend/Dockerfile`) also runs `npm run generate:api`, from
  `backend/target/openapi.json` passed in as the `openapi` build context. That test needs Docker, so it cannot
  run inside the image build: run `./mvnw test -Dtest=OpenApiDocsTests` in `backend/` before
  `docker compose ... --profile app up --build`.
- Follow-up: decide whether `/v3/api-docs` and Swagger UI stay switched on in production
  (`springdoc.api-docs.enabled`, `springdoc.swagger-ui.enabled`).
