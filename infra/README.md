# infra

Everything needed to run AgriTech Connect outside a developer's IDE. Change the server only through
files in this folder and a pull request, never by editing files by hand on the VM (Work Plan 3.6).

| Folder        | Contents                                                                 | Owner   | Planned           |
|---------------|--------------------------------------------------------------------------|---------|-------------------|
| `docker/`     | Compose files: `compose.local.yaml`, `compose.staging.yaml`, `compose.prod.yaml`, Dockerfiles live next to the code | Kalshan | Thu 15 Oct - Sat 24 Oct |
| `caddy/`      | `Caddyfile` - HTTPS for the DuckDNS names, reverse proxy to the server    | Kalshan | Fri 23 Oct        |
| `monitoring/` | Prometheus, Grafana dashboards/alerts, Loki, Alloy config                 | Gayash  | Thu 22 Oct - Mon 26 Oct |
| `scripts/`    | `deploy.sh`, `backup.sh`, `restore.sh` (ATC-106)                          | Winuka  | Thu 22 Oct - Mon 26 Oct |

Secrets never go in this folder. Use `.env.example` with fake values; real values live in GitHub
environment secrets and the server `.env` file only.
