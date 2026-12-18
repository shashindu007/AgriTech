# Logs with Loki and Grafana

Owner: Gayash. Work Plan v1.2, Fri 23 Oct ("JSON logs with request id; Loki + Grafana Alloy;
no phone, email or location in logs").

Every log line the backend writes (`log.info(...)`, `log.error(...)`, Spring's own lines) is
collected and kept for 14 days, so we can search what happened, also on a server we cannot
watch live. Sentry shows errors; metrics show numbers; **logs show the story** around them.

Status: **backend and local stack done.** The server part waits for the Oracle server (ADR-008).

## How a log line travels

```
backend (JSON line on its console) -> Alloy (reads the container's output) -> Loki (stores) -> Grafana (search)
```

- In Docker the backend writes **one JSON object per line** (ECS format), because the compose
  files set `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`. On a laptop with `./mvnw spring-boot:run`
  the logs stay plain text, which is easier to read.
- **Alloy** reads the output of our `backend` containers only. It adds the labels `service`,
  `project` and `level`. It reads them through a **socket proxy**, never the Docker socket
  itself (see "Docker socket" below).
- **Loki** keeps the lines for 14 days. Only `service`, `project` and `level` are labels;
  everything else (the request id, the logger) stays inside the line, so Loki's index stays small.

## Request id

Every request gets an id (`shared/logging/RequestIdFilter`):

- It is in the **`X-Request-Id` response header** of every answer, also errors and 401s.
- It is on **every log line** written while the request runs (`requestId` in the JSON,
  `[id]` in plain text).
- A proxy (Caddy) may send its own `X-Request-Id`. It is kept if it is 8 to 64 plain
  characters (`A-Z a-z 0-9 . _ -`); anything else is replaced with a new id.

When a user reports a problem, ask for the time and, if they can, the request id
(browser dev tools -> Network -> the failed request -> Response headers). Paste it in the
"Request id" box of the "Backend logs" dashboard: you see only that request's lines.

## Privacy (docs/rules/README.md)

Before a JSON line is written, `PersonalDataLogCustomizer` runs every text value (message,
stack trace, request id) through `shared/privacy/PersonalData`, the same rules as Sentry:
phone numbers -> `[phone]`, emails -> `[email]`, exact map points -> `[location]`.
`JsonLogsTests` proves it with Spring Boot's real encoder and our real settings.

The location rule hides any number with 4 or more decimals, so a line like "took 1.23456 s"
shows `took [location] s`. That is expected (Sentry does the same), not a bug.

Still, **do not log personal data on purpose.** Log ids, not names, phones or places:
`log.info("Plot {} created", plotId)`, never `log.info("Plot for {}", farmer.phone())`.
Plain text logs on a laptop are not cleaned; they never leave your computer.

## Docker socket

Alloy has to ask Docker which containers run and read their output. Docker answers through
its socket (`/var/run/docker.sock`). **Whoever can use that socket controls Docker, which means
root on the server.** Mounting it with `:ro` does not help: it only stops the file itself from
being changed, not the commands sent through it.

So only one small container touches the socket: `docker-proxy`
(`tecnativa/docker-socket-proxy`). It lets through only reading containers and their logs
(`CONTAINERS=1`) and listing networks (`NETWORKS=1`), and refuses every write (start, stop,
exec, delete). Alloy needs the networks list: its Docker discovery adds network labels, and
without them it finds no container at all. Both settings only read. It sits on its own
private network (`docker-api`, no internet), and only Alloy joins it.

Do not give the socket to any other container, and do not turn on more proxy settings
without asking the team.

## Memory

| Container | `mem_limit` |
|-----------|-------------|
| Prometheus | 512 MB |
| Loki | 512 MB |
| Alloy | 256 MB |
| Grafana | 256 MB |
| docker-proxy | 64 MB |
| **Total** | **about 1.6 GB** |

Work Plan v1.2 (3.3) planned 1.2 GB for monitoring. Logs need more, so this is about 0.4 GB
over the plan. It still fits on the server (about 3.2 GB stays free). If memory gets tight,
lower Loki and Prometheus to 384 MB first.

## The "Backend logs" dashboard

Grafana -> Dashboards -> AgriTech Connect -> Backend logs.

| Part | What it does |
|------|--------------|
| Environment | The Compose project: `agritech` on a laptop, staging or production on the server |
| Request id | Shows only the lines of one request |
| Text contains | Plain text search in the line |
| Log lines, by level | A sudden jump in ERROR or WARN lines is worth a look |
| Errors | Every ERROR line, with its stack trace |
| All log lines | Everything, filtered by the boxes above |

For your own searches use Grafana -> Explore -> Loki, for example
`{service="backend", level="ERROR"} | json | log_logger=~".*prices.*"`.

## Files

| File | What it does |
|------|--------------|
| `backend/.../shared/logging/RequestIdFilter.java` | The request id (header + `requestId` on log lines) |
| `backend/.../shared/logging/LoggingConfig.java` | Registers the filter first in line. Not a `@Component`: Spring Modulith wraps module beans in proxies, and a proxied filter does not start |
| `backend/.../shared/logging/PersonalDataLogCustomizer.java` | Cleans every text value of a JSON line |
| `backend/.../shared/privacy/PersonalData.java` | The phone, email and location rules (also used by Sentry) |
| `backend/src/main/resources/application.properties` | Request id in plain text lines; the customizer |
| `infra/docker/compose.*.yaml` | `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` for the backend |
| `infra/monitoring/compose.monitoring.yaml` | Loki, Alloy and the socket proxy (with Prometheus and Grafana) |
| `infra/monitoring/loki/loki.yaml` | Loki: local disk, 14 days |
| `infra/monitoring/alloy/config.alloy` | Which containers Alloy reads, and the labels |
| `infra/monitoring/grafana/dashboards/backend-logs.json` | The dashboard |

## Try it on your laptop

Alloy reads container output, so the backend must run **in Docker** this time:

```
docker compose -f infra/docker/compose.local.yaml --profile app up -d --build --wait backend
docker compose -f infra/monitoring/compose.monitoring.yaml --env-file infra/docker/.env up -d --wait
```

1. Make a request that logs something, with your own request id:
   `curl -X DELETE -H "X-Request-Id: my-test-0001" http://localhost:8080/v3/api-docs`
   (Spring logs a WARN: the method is not supported).
2. Grafana <http://localhost:3001> -> Backend logs -> type `my-test-0001` in "Request id".
3. Is Alloy working? `docker compose -f infra/monitoring/compose.monitoring.yaml --env-file infra/docker/.env logs alloy`
4. Stop: the same compose commands with `down` (add `-v` to delete stored logs and numbers).

Alloy has no published port. Windows reserves some port ranges, and Alloy's own web page
is only needed for debugging. Loki is published on `127.0.0.1:3100` only for debugging on your
laptop; Grafana and Alloy reach it inside Docker's network.

## On the server (when it exists)

- Alloy runs next to both stacks and reads the staging and production backend containers;
  the `project` label tells them apart.
- Loki, like Grafana and Prometheus, listens on `127.0.0.1` only.
- Check the Loki volume size once a week during ops duty (14 days of lines should stay small).
