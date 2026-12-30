# Backups and restore (ATC-106)

Owner: Winuka. Server: Kalshan.

| What | Where |
|------|-------|
| Backup script | [infra/scripts/backup.sh](../../infra/scripts/backup.sh) |
| Restore script | [infra/scripts/restore.sh](../../infra/scripts/restore.sh) |
| Nightly schedule | [infra/scripts/systemd/](../../infra/scripts/systemd/) |
| Run history | table `job_runs` in each environment's database (`job_name = 'DB_BACKUP'`) |

## What is backed up

| | |
|---|---|
| What | The whole `agritech` database of an environment (all schemas, PostGIS, owners and grants), as a `pg_dump` custom-format file |
| Not included | Database users and passwords (the init script creates them), Valkey (cache and rate limits only), uploaded files (R2 already), `.env` (password manager) |
| When | Every night at 02:00 Sri Lanka time, and right before every production deploy |
| Where | Cloudflare R2, bucket from `BACKUP_R2_BUCKET`: `<env>/daily/YYYY-MM-DD.dump.age` and `<env>/weekly/YYYY-Www.dump.age`, each with a `.json` manifest |
| Kept | The newest **7 daily** and **4 weekly** backups. The first good backup of each ISO week becomes the weekly one (so a failed Sunday does not lose the week) |
| Encryption | [age](https://age-encryption.org), streamed: the unencrypted dump never touches a disk. The server only has the public key |
| Check | After the upload, the object is downloaded again and its sha256 compared |
| RPO (data we can lose) | Up to 24 hours (one nightly backup), less around production deploys |
| RTO (time to restore) | Minutes for today's database size (drill below: 9 s). Measure again at every drill |

Why the script deletes old backups by count instead of an R2 lifecycle rule: a lifecycle rule
deletes by age, so if backups silently stopped for 8 days it would delete the last good daily
backups. Counting only ever deletes after a newer backup succeeded.

## Settings

In `/opt/agritech/<env>/.env` on the server (mode 600). Never in Git.

| Key | Value |
|-----|-------|
| `BACKUP_R2_ENDPOINT` | `https://<account-id>.r2.cloudflarestorage.com` |
| `BACKUP_R2_BUCKET` | e.g. `agritech-backups` (private bucket, only for backups) |
| `BACKUP_R2_ACCESS_KEY_ID` / `BACKUP_R2_SECRET_ACCESS_KEY` | R2 API token with **Object Read & Write** on that bucket only |
| `BACKUP_AGE_RECIPIENTS` | The age **public** key(s), `age1...`, separated by spaces |

## Keys

```bash
age-keygen -o agritech-backup-2026.key     # on your own computer, not on the server
```

- The file holds the **private** key (`AGE-SECRET-KEY-1...`). Store it in the team password manager
  (two maintainers can open it), then delete the file. Without it no backup can ever be read.
- Put only the **public** key (printed by `age-keygen`, `age1...`) into `BACKUP_AGE_RECIPIENTS`.
- Rotation (yearly, or at once if the private key may have leaked): make a new key, set
  `BACKUP_AGE_RECIPIENTS="<new> <old>"` for 5 weeks (until every kept backup can be read with the new
  key), then remove the old one. Backups made before stay readable with the old private key only,
  so keep it until they are deleted.

## Server setup (manual, once)

The scripts must be in `/opt/agritech/scripts/` (owned by root), and the user `deploy` may use Docker.
Each environment has its folder with `compose.yaml` (service `postgres`) and `.env`. Then:

```bash
sudo install -m 644 infra/scripts/systemd/agritech-backup@.service infra/scripts/systemd/agritech-backup@.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now agritech-backup@production.timer
sudo systemctl enable --now agritech-backup@staging.timer        # optional
systemctl list-timers 'agritech-backup@*'                       # next run
sudo systemctl start agritech-backup@production.service          # one backup now, to test
journalctl -u agritech-backup@production.service -n 50          # its log
```

## Is the last backup OK?

```sql
select id, status, started_at, finished_at, error_message, details
from job_runs where job_name = 'DB_BACKUP' order by started_at desc limit 5;
```

Nobody has to look every day. The backend reads this table every 5 minutes and gives Prometheus two
numbers, and Grafana sends an email when the last backup failed or no backup worked for 26 hours
([monitoring.md](monitoring.md#database-backup)):

| Number | Meaning |
|--------|---------|
| `agritech_backup_age_seconds` | Age of the newest good backup. A run that was killed and never finished does not count |
| `agritech_backup_failed` | `1` when the last finished run failed |

systemd also marks a failed run (`systemctl --failed`).

## Restore drill

Do it once a month, and after any change to the backup scripts. It never touches the live database.

```bash
sudo -iu deploy
/opt/agritech/scripts/restore.sh production --list                         # pick a backup
/opt/agritech/scripts/restore.sh production daily/2026-11-03.dump.age agritech_restore_drill
#   -> paste the private key from the password manager, then Ctrl-D (it is kept in memory only)
```

The script downloads the backup, checks its sha256 against the manifest, creates the new database,
decrypts and restores it in one transaction, and prints a report:

```
Restore report: production daily/2026-11-03.dump.age -> database agritech_restore_drill (3s)
  PASS   checksum: sha256 matches the manifest
  PASS   flyway: version 202612300915, same as when the backup was made
  PASS   postgis: version 3.5.2 is installed
  PASS   app user: agritech_app can connect and read tables
  PASS   row counts: all tables match the manifest
RESULT: OK
```

`WARN row counts differ` can happen when rows were written while the backup ran; compare the two
lines it prints. Any `FAIL` means the drill failed: tell the team.

Afterwards, remove the drill database and write a line in the log below:

```bash
cd /opt/agritech/production && BACKEND_TAG=x docker compose exec postgres dropdb -U postgres agritech_restore_drill
```

In the restored database, the newest `DB_BACKUP` row in `job_runs` is `RUNNING`: it is the run that
made the backup (it was still running when the dump was taken). That is expected.

### Real recovery (the live database is lost or broken)

1. Stop the backend: `cd /opt/agritech/production && BACKEND_TAG=x docker compose stop backend`.
2. New server or empty volume: start only `postgres` so the init script creates the users.
3. `restore.sh production <key> agritech --force`: replaces the live database (it refuses while the backend runs).
   It drops the old database only after the backup is downloaded, its checksum is right and your key opens it. If one of these fails, nothing is dropped.
4. Deploy the version that matches the backup's Flyway version (or newer):
   `deploy.sh production vX.Y.Z` (it comes with the deploy workflow). Check the app, then tell users what time the data is from.

## Drill log

| Date | Who | Backup | Where | Duration | Result |
|------|-----|--------|-------|----------|--------|
| 2026-11-03 | Winuka | `production/daily/2026-11-03.dump.age` (stand-in data) | Local drill: real backend image + PostGIS 17 in Docker, S3 stand-in instead of R2 | 3 s | OK, 5 of 5 checks passed. Pruning (10 -> 7 daily, 6 -> 4 weekly), FAILED row on a wrong R2 key and the alert query were also tested |
| 2026-12-30 | Winuka | `production/daily/2026-12-30.dump.age` (made-up data of the load test, 701 users) | Local drill: `compose.prod.yaml` with the real backend image, S3 stand-in instead of R2 | 9 s | OK, 5 of 5 checks passed, and the backend started on the restored copy. A damaged file, a wrong key, a used name and a running backend were all refused. The alert fired after a failed backup and ended after the next good one |
| | | | First drill on the real server, with R2 | | |
