# syntax=docker/dockerfile:1
#
# Website image for running the whole app locally in Docker (infra/docker/compose.local.yaml).
# In production the website is hosted on Cloudflare Pages, not in this container.
#
#   docker build -t agritech-frontend frontend/
#
# Tests and lint are not run here: CI runs them on every pull request.

# ---- Stage 1: build the website -----------------------------------------------
FROM node:26-alpine AS build
WORKDIR /app

# Dependencies first: cached until package.json or package-lock.json changes.
# --ignore-scripts: packages may not run their own install scripts (same rule as CI).
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts --no-audit --no-fund

COPY . .
RUN npm run build

# ---- Stage 2: serve the built files -------------------------------------------
# "unprivileged" = nginx runs as a normal user (not root) and listens on port 8080
FROM nginxinc/nginx-unprivileged:1.31-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

# The base image already runs as user 101 (nginx). Saying it here too stops the Trivy scan from
# reporting a false "runs as root" finding (DS-0002), because Trivy only reads this file.
USER 101

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=10s --retries=5 \
	CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
