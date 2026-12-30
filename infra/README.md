# infra

Everything needed to run AgriTech Connect outside a developer's IDE. Change the server only through
files in this folder and a pull request, never by editing files by hand on the VM (Work Plan 3.6).

| Folder        | Contents                                                                 | Owner   | Planned           |
|---------------|--------------------------------------------------------------------------|---------|-------------------|
| `docker/`     | Compose files: `compose.local.yaml`, `compose.staging.yaml`, `compose.prod.yaml`, Dockerfiles live next to the code | Kalshan | Thu 15 Oct - Sat 24 Oct |
| `caddy/`      | `Caddyfile` - HTTPS for the DuckDNS names, reverse proxy to the server    | Kalshan | Fri 23 Oct        |
| `monitoring/` | Prometheus, Grafana dashboards/alerts, Loki, Alloy config                 | Gayash  | Thu 22 Oct - Mon 26 Oct |
| `scripts/`    | `deploy.sh`, `backup.sh`, `restore.sh` (ATC-106)                          | Winuka  | Thu 22 Oct - Mon 26 Oct |
| `scripts/check-server.sh` | Checks a running server ([below](#check-a-server))            | Kalshan | Wed 30 Dec        |

Secrets never go in this folder. Use `.env.example` with fake values; real values live in GitHub
environment secrets and the server `.env` file only.

## Local database and cache

`docker/compose.local.yaml` runs PostgreSQL 17 + PostGIS and Valkey for development.

```bash
cp infra/docker/.env.example infra/docker/.env      # once; then change the passwords in .env
docker compose -f infra/docker/compose.local.yaml up -d --wait
docker compose -f infra/docker/compose.local.yaml ps      # both services "healthy"
```

The backend reads the same `infra/docker/.env`, so `cd backend && ./mvnw spring-boot:run` connects
without extra setup. Flyway creates the tables on startup.

"Ports are not available" on `up`: something else (often PostgreSQL or Redis installed directly on
Windows) already uses 5432 or 6379. Set another port in `.env`, e.g. `POSTGRES_PORT=5433`, and run `up` again.

| Task | Command (from the repository root) |
|------|---------|
| Stop (keep data) | `docker compose -f infra/docker/compose.local.yaml down` |
| Reset everything (deletes all local data) | `docker compose -f infra/docker/compose.local.yaml down -v` |
| SQL shell as admin | `docker compose -f infra/docker/compose.local.yaml exec postgres psql -U postgres -d agritech` |
| SQL shell as the app user | `docker compose -f infra/docker/compose.local.yaml exec postgres psql -h localhost -U agritech_app -d agritech` (asks for `AGRITECH_APP_PASSWORD`) |
| Valkey shell | `docker compose -f infra/docker/compose.local.yaml exec valkey valkey-cli` then `AUTH <VALKEY_PASSWORD>` |

### Database users
`docker/postgres/init/01-roles-and-schema.sh` creates two users (plus the `postgres` superuser):

| User | Used by | Can do |
|------|---------|--------|
| `agritech_migrator` | Flyway, at application startup | Owns schema `agritech`: create, change and drop tables |
| `agritech_app` | The running application | Read and write rows only (`SELECT`, `INSERT`, `UPDATE`, `DELETE`) |

So even a bug or SQL injection in the application cannot drop or change tables. New tables need no
extra `GRANT`: default privileges give `agritech_app` access to every table the migrator creates.

The init script only runs when the database volume is **empty** (the first `up`). After changing the
script or the passwords in `.env`, reset with `down -v` and start again.

### The database image
Every Compose file and the backend tests use the same image: `imresamu/postgis:17-3.5.4-alpine3.23`
(PostgreSQL 17, PostGIS 3.5). The official `postgis/postgis` has no version for ARM, and the Oracle server is
ARM. This one is built by a PostGIS community member from the same files.

- **The digest (`@sha256:...`) fixes the exact build**, because the tag gets new builds. Dependabot does not see
  it, so update it by hand: read the digest on Docker Hub, then change the three Compose files and
  `TestcontainersConfiguration` in one pull request. `DatabaseImageTests` fails when one is forgotten.
- **PostgreSQL is 17.12 on ARM and 17.7 on a PC (amd64).** The builder updates ARM more often. Both read the same
  data and SQL. Never put a real server on amd64 with this image: look for a newer build first.
- **Your local database starts empty after this change (30 Dec 2026).** Alpine sorts text differently from the old
  Debian image, so the new image has its own volume. The old one is not deleted. When you do not need it any
  more: `docker volume rm agritech_postgres-data`.
- **Names sort by letter code:** capital letters come before small ones. Use `order by lower(name)` for names that
  users type.

### Add an extension
The init script installs the extensions `postgis` and `pg_trgm` (produce search, ATC-057). A database
that was made before 23 Dec 2026 has no `pg_trgm`, and the backend stops at startup with a message
about it. Install it once, also on staging and production before updating the backend there. Your data
stays. On your computer:

```bash
docker compose -f infra/docker/compose.local.yaml exec postgres psql -U postgres -d agritech -c "CREATE EXTENSION IF NOT EXISTS pg_trgm SCHEMA public"
```

## Run the whole app in Docker

Use this to try the app without Java or Node on your computer, or to test the Docker images.
For daily coding, keep running only the database + cache (above) and start the backend with
`./mvnw spring-boot:run` and the website with `npm run dev`.

```bash
docker compose -f infra/docker/compose.local.yaml --profile app up -d --build --wait
```

| What | Where |
|------|-------|
| Website | <http://localhost:3000> (`WEB_PORT` in `.env`) |
| Backend | <http://localhost:8080> (`BACKEND_PORT` in `.env`) |
| Backend health | <http://localhost:8080/health> |
| Backend metrics (private port) | <http://localhost:9091/actuator/prometheus> when started with `./mvnw spring-boot:run` |

- `--build` builds the images again from your code. The first build takes a few minutes (it downloads
  Java, Node and all libraries); later builds reuse the cache and are much faster.
- The website container forwards `/api` to the backend container, like the Cloudflare Pages Function
  does in production.
- Stop everything: `docker compose -f infra/docker/compose.local.yaml --profile app down`.
- "Port is already allocated" for 8080: `./mvnw spring-boot:run` is still running. Stop it, or set
  another `BACKEND_PORT` in `.env`.

The images are built from [backend/Dockerfile](../backend/Dockerfile) and
[frontend/Dockerfile](../frontend/Dockerfile). Both run as a normal user (not root), and both base
images exist for amd64 and arm64 (the Oracle Ampere server).

## Check a server

`scripts/check-server.sh` checks staging or production on the server itself. It only reads and changes nothing, so
you can run it at any time:

```bash
infra/scripts/check-server.sh staging      # or production
```

It prints one `PASS` or `FAIL` line for each check and ends with `RESULT: OK` or `RESULT: FAILED` (exit code 1). It checks that:

- the database, the cache and the backend are healthy, use ARM images and did not run out of memory
- the database and the cache have no port outside Docker, and the backend is only open for Caddy
- `/health` answers, and production hides the list of all endpoints
- all migrations worked, and `agritech_app` cannot create tables or change the audit history

It expects the files of the environment in `/opt/agritech/staging` or `/opt/agritech/production`
(`compose.yaml` and `.env`), see [the runbook](../docs/runbook/server-setup.md). It does not check Caddy, HTTPS, the firewall, backups, email or Cloudflare R2.

### Rehearsal on an ARM computer

The workflow [Server rehearsal](../.github/workflows/server-rehearsal.yml) starts both Compose files on an ARM
computer of GitHub, with an empty database and made-up passwords. It saves a farm as a made-up farmer, restarts
everything like a deploy and like a reboot, and checks that the farm is still there. Then it runs the script above.

- It runs on pull requests that change the server Compose files, the database start scripts, the backend
  Dockerfile, `check-server.sh` or the workflow.
- Before a release, start it by hand: **Actions > Server rehearsal > Run workflow**. Write the tag of the image,
  for example `v1.0.0`, to try exactly what the server will pull. Without a tag it builds the image from the branch.
- The run summary shows the checks, the start time and the memory. On 30 December 2026 the first start of production
  took 22 seconds, and the backend used about 780 MB of its 2 GB.

## Backend image in GHCR (for the Ampere server)

CI builds the backend image for `linux/arm64` and pushes it to
`ghcr.io/shashindu007/agritech-backend` (tags and releases: [docs/ci-and-code-quality.md](../docs/ci-and-code-quality.md#image-and-releases)).
The server pulls that image instead of building it.

The repository is private, so the image is private too. To pull it, the server logs in once with a
token that can **only read packages**:

1. A maintainer creates a GitHub personal access token (classic) with only the `read:packages` scope
   and saves it in the team password manager. Never in Git, chat or screenshots.
2. On the server, log in (the token is read from the terminal, so it does not end up in the shell history):

   ```bash
   docker login ghcr.io -u <github-username> --password-stdin
   ```

3. Pull a fixed version or commit, never a moving tag:

   ```bash
   docker pull ghcr.io/shashindu007/agritech-backend:v0.1.0
   docker pull ghcr.io/shashindu007/agritech-backend:sha-1a2b3c4
   ```

Docker keeps the login in `~/.docker/config.json` on the server. When the token expires, create a new
one and log in again.
