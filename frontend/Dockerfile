# syntax=docker/dockerfile:1
#
# Website image for running the whole app locally in Docker (infra/docker/compose.local.yaml).
# In production the website is hosted on Cloudflare Pages, not in this container.
#
#   cd backend && ./mvnw test -Dtest=OpenApiDocsTests && cd ..    (writes backend/target/openapi.json)
#   docker build --build-context openapi=backend/target -t agritech-frontend frontend/
#
# The API types are generated here from openapi.json, as in CI (ADR-006). The OpenAPI file comes
# from a backend test that needs Docker (Testcontainers), so it cannot run inside this build: run
# it first. compose.local.yaml passes backend/target as the "openapi" build context for you.
#
# Tests and lint are not run here: CI runs them on every pull request.

# ---- Stage 1: build the website -----------------------------------------------
FROM node:24-alpine AS build
WORKDIR /app

# Dependencies first: cached until package.json or package-lock.json changes.
# --ignore-scripts: packages may not run their own install scripts (same rule as CI).
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts --no-audit --no-fund

COPY . .

# API types (never committed): npm run generate:api reads ../backend/target/openapi.json
COPY --from=openapi openapi.json /backend/target/openapi.json
RUN npm run generate:api

RUN npm run build

# ---- Stage 2: serve the built files -------------------------------------------
# "unprivileged" = nginx runs as a normal user (not root) and listens on port 8080
FROM nginxinc/nginx-unprivileged:1.29-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

# The base image already runs as user 101 (nginx). Saying it here too stops the Trivy scan from
# reporting a false "runs as root" finding (DS-0002), because Trivy only reads this file.
USER 101

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=10s --retries=5 \
	CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
