# ADR-008: Hosting, and how we work while we have no server

- **Status:** Accepted
- **Date:** 2026-11-04 (proposed), 2026-11-12 (accepted: host at the end of implementation)
- **Deciders:** Winuka, Kalshan, Gayash


## Context

### The hosting plan
Development Work Plan v1.2, section 3.1:

| Part | Where (free) |
|------|--------------|
| Website | Cloudflare Pages |
| Server, PostgreSQL + PostGIS, Valkey, Caddy, monitoring | Oracle Cloud Always Free **Ampere A1** VM, 2 OCPU / 12 GB, Ubuntu 24.04 |
| Photos, documents, backups | Cloudflare R2 |

We chose Oracle Ampere because it is the only free option with enough memory. The memory plan
(Work Plan 3.3) needs about 8.4 GB for production, staging and monitoring together. Other free
servers have about 1 GB. Ampere is an **ARM** computer, so our images are built for `linux/arm64`.

### What happened
- For several days (early November 2026), every try to create the Ampere VM failed with:
  `Out of capacity for shape VM.Standard.A1.Flex in availability domain AD-1`.
- We tried 2 OCPU / 12 GB and 1 OCPU / 6 GB, at different times of day. Same error.
- Our region, India West (Mumbai, `ap-mumbai-1`), has only one availability domain, so "try a different
  availability domain" is not possible.
- The Work Plan says to upgrade the account to **Pay As You Go**: it stays free inside the Always Free
  limits and gets Ampere capacity more easily. It needs a **credit card**, and the team does not have one.
- The free **E2.1.Micro** VM can be created, but it has 1 OCPU / **1 GB**, an **AMD (x86) CPU, not ARM**,
  and it **cannot be resized** later.
- The Work Plan has no spare time (section 1.1), so feature work cannot stop and wait for a server.

## Decision
1. **Build the features now, on our laptops**, with `infra/docker/compose.local.yaml`. Nobody waits for the server.
2. **Do every DevOps part that does not need a server now** (write it and test it locally). Only the steps
   that must be typed on the server wait.
3. **Keep trying to get the Ampere VM**: try once or twice a day, early morning is best. Each member may
   try from their **own** Oracle account; whoever gets it shares access through the team password manager.
4. **Host at the end of implementation (team decision, 12 Nov).** We keep the Work Plan, but nothing
   goes live until the features are built. Until then there is no staging server, no auto-deploy and no
   weekly ops duty. The server (Ampere, or Plan B from Options) is chosen and set up at that time.
5. **Auto-deploy stays off until the server exists.** The deploy workflow must not run on every merge
   to main while there is no server, or every merge shows a failed run.
6. **Hard deadline:** the first real deploy must be done before the pilot (Thu 7 Jan). Keep at least
   2 free days for it; do not plan it for the last day. The pilot cannot run on laptops.

### What is ready without a server, and what waits

| Ready now (no server needed) | Owner |
|------------------------------|-------|
| CI pipeline; backend image built for arm64 and pushed to GHCR; Dependabot | Winuka |
| Deploy, backup and restore scripts + runbooks; local restore drill passed on 3 Nov (branch `feature/github-and-docker-setup`) | Winuka |
| `compose.staging.yaml`, `compose.prod.yaml`, `Caddyfile`, `USER 101` fix (PR #27) | Kalshan |
| R2 buckets, Cloudflare Pages, Sentry, email sending: these never needed the Oracle server | Gayash, Kalshan |

| Waits for the server | Owner |
|----------------------|-------|
| Server setup: deploy user, folders, scripts, GHCR login ([runbook](../runbook/server-setup.md)) | Kalshan (with Winuka) |
| DuckDNS names and HTTPS certificates (Caddy) | Kalshan |
| Auto-deploy to staging, production deploy on a tag | Winuka |
| Nightly backups on the server, restore drill with real R2 | Winuka |
| Metrics, logs, uptime checks and alerts on the server; `/api` target of the Pages Function | Gayash |

When the server arrives, switch things on in this order: 1. server setup, 2. staging stack,
3. Caddy + DuckDNS, 4. auto-deploy, 5. uptime checks + `/api`, 6. nightly backup timer,
7. monitoring, 8. production stack. The commands are in [runbook/server-setup.md](../runbook/server-setup.md).

## Options considered
| Option | Pros | Cons |
|--------|------|------|
| Oracle Ampere A1, 2 OCPU / 12 GB (**chosen, when we get it**) | Free; enough memory for the whole memory plan; ARM images already built | No capacity in Mumbai now; idle VMs on free-only accounts can be taken back |
| Oracle Pay As You Go upgrade | Free inside the limits; Ampere capacity easier; no idle reclaiming | Needs a credit card |
| Oracle E2.1.Micro (2 allowed) | Free and available now | 1 GB each; AMD not ARM; cannot be resized; the whole stack does not fit |
| **Plan B (no card):** Neon (PostgreSQL + PostGIS) + Upstash (Redis) + E2.1.Micro for backend + Caddy | No card; database and cache are off the small VM, so 1 GB is enough for the backend | More accounts and services; free limits change, check them first; needs an amd64 backend image |
| Work Plan fallback: Neon + Upstash + Google Cloud Run | Already in the Work Plan (3.1) | Google Cloud needs a billing account with a card |
| AWS / GCP / Azure free tiers | Well known | About 1 GB RAM; usually need a card; some are free for 12 months only |

**Checked again on 30 Dec 2026:** with today's limits Neon stops after about 17 days a month, because our app never lets it rest.
Two other ways need no card: a student credit at Azure, and *two* Micro servers. The comparison and a proposal for 3 January are in
[runbook/plan-b.md](../runbook/plan-b.md). The team has not decided yet.

## Consequences
- **Easier:** feature work is not blocked. Most DevOps files are written and tested before the server exists.
- **Harder / risks of hosting late:**
  - The deploy path (GitHub Actions → SSH → `deploy.sh`) is not tested on a real server until late.
  - No shared staging link for demos; the weekly ops duty (Work Plan 3.6) cannot start.
  - Bugs that only appear on a real server (HTTPS, cookies, a fresh database) are found late.
  - Many parts meet for the first time near the deadline ("big bang" integration).
- **How we lower the risk:**
  - Run the whole app in Docker often: `docker compose -f infra/docker/compose.local.yaml --profile app up -d --build --wait`.
  - Sometimes reset the local database (`down -v`) so all Flyway migrations run from an empty database.
  - Keep 1-2 days free for the first real deploy; do not plan it for the last day.
- **Fixed on 30 Dec 2026:** `postgis/postgis:17-3.5` exists **only for amd64**, so PostgreSQL would not start
  on ARM. We use `imresamu/postgis` now (amd64 + arm64), everywhere: local Compose, server Compose files and
  the backend tests. How to update it: [infra/README.md](../../infra/README.md#the-database-image).
- **If we use Plan B on E2.1.Micro (amd64):** CI must also build a `linux/amd64` backend image, and
  `.github/workflows/deploy.yml` must stop requiring `linux/arm64`. The app code does not change: Java
  and the website do not depend on the CPU type, only the images do.
- **Server setup needs one extra step** (PR #27): copy `infra/docker/postgres/init` to `/opt/agritech/postgres-init`.

---


