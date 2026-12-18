# Metrics with Prometheus and Grafana

Owner: Gayash. Work Plan v1.2, Fri 23 Oct ("Actuator + Micrometer Prometheus endpoint, private;
Prometheus + Grafana; first dashboard").

The backend counts things all the time: requests, response times, errors, memory, CPU,
database connections. **Prometheus** asks the backend for these numbers every 15 seconds
("scraping") and keeps them for 15 days. **Grafana** draws them as charts. Sentry tells us
*that* something broke; metrics tell us *how the system behaves* over time (slow, busy, full).

Status: **backend and local stack done.** The server part waits for the Oracle server (ADR-008).
Grafana alerts are in [docs/runbook/monitoring.md](../runbook/monitoring.md).

## Two ports: public and private

| Port | What is on it | Who can reach it |
|------|---------------|------------------|
| `8080` | The API, and `GET /health` (only `{"status":"UP"}` or 503, no details) | Everyone, through Caddy |
| `9091` | `/actuator/health` (with details) and `/actuator/prometheus` | Only Prometheus. Compose never publishes this port |

The metrics show the names of our endpoints and how the server is doing, so they must never
be public. On port 8080, `/actuator/**` answers 401. `MonitoringEndpointsTests` and
`SecurityTests` prove this.

- The Docker health check, `deploy.sh` and uptime checks use **`/health`** (it was
  `/actuator/health` before).
- Only `health` and `prometheus` are switched on. Do not add more actuator endpoints
  (`env`, `beans`, `heapdump` show secrets or memory) without asking the team.
- The port is `MANAGEMENT_PORT` (default 9091) in `application.properties`.

## Files

| File | What it does |
|------|--------------|
| `backend/pom.xml` | `micrometer-registry-prometheus`: prints the numbers in Prometheus's format |
| `backend/src/main/resources/application.properties` | Private port, `/health`, response time histograms, `application` tag |
| `backend/.../shared/security/SecurityConfig.java` | `/health` public; actuator open only on the private port |
| `infra/monitoring/compose.monitoring.yaml` | Prometheus and Grafana, ports on localhost only |
| `infra/monitoring/prometheus/prometheus.yml` | What Prometheus scrapes, and how often |
| `infra/monitoring/grafana/provisioning/` | Grafana gets the Prometheus data source and our dashboards when it starts |
| `infra/monitoring/grafana/dashboards/backend-overview.json` | The first dashboard |
| `infra/monitoring/grafana/provisioning/alerting/` | Alert rules and the team email ([runbook](../runbook/monitoring.md)) |

## The "Backend overview" dashboard

Grafana -> Dashboards -> AgriTech Connect -> Backend overview. Pick the environment at the top.

| Panel | What to look for |
|-------|------------------|
| Backend up | `DOWN` = Prometheus cannot reach the backend |
| Running for | Drops to 0 after every restart or deploy |
| Server errors (5xx), last hour | Above 0: open Sentry, the error is there with its stack trace |
| Requests per second, by status | Many 401/403 suddenly can mean a broken sign-in or someone probing |
| Response time (95th percentile) | 95 % of requests are faster than this line |
| Slowest endpoints | Which endpoint to make faster first |
| Java memory (heap) | Used keeps growing and never drops: maybe a memory leak |
| CPU use | Backend vs. the whole machine |
| Database connections | "Waiting" above 0 for a long time: requests wait for the database |

Dashboards live in Git. Grafana does not let you save changes in the screen: export the
JSON (Share -> Export), put it in `infra/monitoring/grafana/dashboards/` and open a PR.

## Try it on your laptop

1. `infra/docker/.env` needs `GRAFANA_ADMIN_PASSWORD` (see `.env.example`).
2. Start the database and Valkey, then the backend:

   ```
   docker compose -f infra/docker/compose.local.yaml up -d --wait
   cd backend && ./mvnw spring-boot:run
   ```

3. In a second terminal, from the repository root, start Prometheus and Grafana:

   ```
   docker compose -f infra/monitoring/compose.monitoring.yaml --env-file infra/docker/.env up -d --wait
   ```

4. Prometheus: <http://localhost:9090> -> Status -> Targets. `agritech-backend` must be `UP`.
5. Grafana: <http://localhost:3001>, user `admin`, password from `.env`. Open the dashboard.
   Call a few endpoints (`curl http://localhost:8080/health`) and watch the charts move.
6. Stop it: `docker compose -f infra/monitoring/compose.monitoring.yaml --env-file infra/docker/.env down`
   (add `-v` to also delete the stored numbers). Every command needs `--env-file`, also `down`.

Windows sometimes reserves port 3001 (error `bind: An attempt was made to access a socket in a
way forbidden`; `netsh interface ipv4 show excludedportrange protocol=tcp` lists the reserved
ports). Then set another port in `infra/docker/.env`, for example `GRAFANA_PORT=4001`.

Prometheus scrapes `host.docker.internal:9091`, which is a backend started with
`./mvnw spring-boot:run`. The backend in `compose.local.yaml --profile app` does not publish
port 9091, so it is not scraped.

## On the server (when it exists)

Not set up yet. The plan:

- One monitoring stack for both environments, with `mem_limit` as in the memory plan
  (Work Plan 3.3).
- The staging and production backends join a shared Docker network with Prometheus, and
  `prometheus.yml` gets one target each (`environment: staging` / `production`).
- Grafana stays on `127.0.0.1`. Open it from your laptop with an SSH tunnel:
  `ssh -L 3001:127.0.0.1:3001 <user>@<server>`, then <http://localhost:3001>.
- `GRAFANA_ADMIN_PASSWORD` lives only in the server `.env` and the team password manager.
  Every member gets their own Grafana user; do not share the admin login.
