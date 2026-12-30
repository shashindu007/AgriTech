# Runbook: monitoring alerts

Owner: Gayash. Work Plan v1.2, Sat 24 Oct - Mon 26 Oct ("Grafana alerts (errors, disk, memory,
failed jobs); monitoring part of runbook").

When Grafana sends an alert email, find the alert below and do the first steps in order.
How the metrics work: [docs/monitoring/metrics.md](../monitoring/metrics.md).

Status: **alert rules done and tested on a laptop.** Email and the server part wait for the
Oracle server (ADR-008). UptimeRobot checks wait for the HTTPS names (Caddy + DuckDNS).

## How alerts work

- Grafana checks every rule **once a minute** against Prometheus.
- A rule that breaks its limit is first **Pending**. If it is still broken after its waiting
  time ("for"), it becomes **Firing** and the team gets one email. When it is fine again, a
  **Resolved** email follows.
- Still firing after 4 hours: the email is sent again.
- The rules are files in Git: `infra/monitoring/grafana/provisioning/alerting/`. Change them there
  and open a PR; Grafana does not let you edit them in the screen.
- See all rules: Grafana -> Alerting -> Alert rules -> folder "AgriTech Connect".

## Who reacts

- Whoever is on **ops duty** that week (Work Plan section 8) checks the email first.
- Weekly ops duty starts when the server exists (ADR-008). Until then nobody is on duty.
- Write what you found and did in the team chat. If it took more than a quick restart, add a
  short note to the pull request or issue that fixes it.

## The alerts

| Alert | Limit | Waits | Severity |
|-------|-------|-------|----------|
| [Backend down](#backend-down) | Prometheus cannot reach the backend | 2 min | critical |
| [Server errors (5xx)](#server-errors-5xx) | More than 5 requests with a 5xx status in 5 minutes | none | warning |
| [Java memory almost full](#java-memory-almost-full) | More than 90 % of the Java heap used | 10 min | warning |
| [Disk almost full](#disk-almost-full) | Less than 10 % of the disk free | 5 min | critical |
| [Failed background jobs](#failed-background-jobs) | A job failed in the last hour, also after its retries | none | warning |
| [Database backup](#database-backup) | The last backup failed, or there was no good one for 26 hours | 5 min | critical |

### Backend down

The backend did not answer Prometheus for 2 minutes. Users probably see errors.

1. Check the public health check: `curl https://<api-name>/health`. `{"status":"UP"}` means the
   backend works and only Prometheus cannot reach it (go to step 4).
2. On the server, see if the container runs: `docker ps -a`. `Exited` or `Restarting`: read the last
   log lines with `docker logs --tail 100 agritech-production-backend-1`, or in Grafana -> Explore ->
   Loki. More commands: [server-setup.md](server-setup.md#everyday-work).
3. A deploy just ran? Roll back with the deploy script (`docs/runbook/deploy.md`, Winuka).
4. Backend runs but Prometheus cannot reach it: Prometheus -> Status -> Targets shows the error.
   Usually the Docker network or the private port 9091.

### Server errors (5xx)

More than 5 requests failed with a server error (500-599) in 5 minutes.

1. Open **Sentry** (project `agritech-api`). The error is there with its stack trace, the endpoint
   and the release. See [docs/monitoring/sentry.md](../monitoring/sentry.md).
2. Open the "Backend overview" dashboard: which endpoint, and did it start after a deploy?
3. Many errors right after a deploy: roll back, then fix it in a PR.
4. Errors from the database (connection refused, too many connections): check the database
   container and the "Database connections" panel.

### Java memory almost full

The backend has used more than 90 % of its Java memory (heap) for 10 minutes. If it reaches 100 %,
the backend stops with `OutOfMemoryError`.

1. Dashboard panel "Java memory (heap)": does "used" drop after a while (normal), or does it only
   grow (maybe a memory leak)?
2. Look at the "Requests per second" panel: a sudden big load can explain it.
3. Short-term fix: restart the backend container (`docker restart agritech-production-backend-1`).
   Users see errors for about a minute.
4. If it comes back, tell the team: something keeps too much in memory, or `mem_limit` in the
   memory plan (Work Plan 3.3) is too small.

### Disk almost full

Less than 10 % of the disk is free. When the disk is full, PostgreSQL stops writing, and uploads,
logs and backups fail.

1. On the server: `df -h` shows which disk; `docker system df` shows how much Docker uses.
2. Old Docker images are the usual cause: `docker image prune` removes images no container uses.
   Ask the team before you delete anything else (volumes hold the database).
3. Check that Prometheus (15 days) and Loki keep only their set number of days.
4. Never delete database files or backups by hand.

### Failed background jobs

JobRunr runs our background jobs. A job that throws an error is tried again. This alert means that
the retries failed too.

| Job | Runs | When it fails |
|-----|------|---------------|
| `weather-alerts` ([docs/weather.md](../weather.md)) | Every hour | Farmers see older weather alerts |
| `notification-emails` ([docs/notifications.md](../notifications.md)) | Every minute | News by email comes later |
| `notification-push-messages` ([docs/notifications.md](../notifications.md)) | Every minute | Push messages come later |

1. Read the error in Sentry or in Grafana -> Explore -> Loki. The weather job logs
   `Weather alerts of district ... could not be checked` with the reason.
2. Did the next run work? Then there is nothing to repair: a run always checks everything again.
3. It fails every time: fix it in a PR. Until then, `JOBS_ENABLED=false` stops **all** background jobs.

Open-Meteo being down is not a failed job: the alerts stay as they are, and the next run tries again. It is
the same for the email server and the push services: `notification_deliveries` says what did not go out.

### Database backup

The backup of last night failed, or no backup has worked for 26 hours. The website still works, but
after a crash we would lose more data than planned. Repair it the same day.

1. On the server, read why: `journalctl -u agritech-backup@production.service -n 50`. The same reason
   is in the table `job_runs` ([backup-restore.md](backup-restore.md#is-the-last-backup-ok)).
2. No run in the last night: `systemctl list-timers 'agritech-backup@*'` must show the next one. If it
   does not, switch the timer on again ([server setup](backup-restore.md#server-setup-manual-once)).
3. Usual reasons: the R2 key is no longer valid, or the disk is full.
4. Repaired: `sudo systemctl start agritech-backup@production.service` makes a backup now. The alert
   ends a few minutes after it worked.

Where no backup ever ran, such as a laptop, this alert stays quiet. So check `list-timers` by hand
after you set up a new server.

## Email setup (on the server)

On a laptop, email is **off**: alerts only show in Grafana. On the server, set these in the
server `.env` (values from the team password manager, never in Git):

| Key | What |
|-----|------|
| `GRAFANA_ALERT_EMAILS` | The team's addresses, comma-separated |
| `GRAFANA_SMTP_ENABLED` | `true` |
| `GRAFANA_SMTP_HOST` | Email server and port, for example `smtp.example.com:587` |
| `GRAFANA_SMTP_USER`, `GRAFANA_SMTP_PASSWORD` | Login for the email server |
| `GRAFANA_SMTP_FROM_ADDRESS` | The sender address |

Use the same email service the backend uses for sign-up emails (set up in the DevOps phase).
To test it: Grafana -> Alerting -> Contact points -> `team-email` -> **Test**.

## Try it on your laptop

1. Start the database, the backend and the monitoring stack as in
   [metrics.md, "Try it on your laptop"](../monitoring/metrics.md#try-it-on-your-laptop).
2. Grafana -> Alerting -> Alert rules: all rules are in the folder "AgriTech Connect" and **Normal**.
   (On a laptop with less than 10 % free disk, "Disk almost full" fires after 5 minutes. That is
   correct: it measures the disk the backend runs on.)
3. Stop the backend (Ctrl+C in its terminal). After about 1 minute "Backend down" is **Pending**,
   after 2 more minutes **Firing**.
4. Start the backend again. Within a few minutes the rule is **Normal** again.
