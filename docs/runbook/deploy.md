# Deploying the backend

How the backend gets onto the Oracle Ampere server, and what to do when a deploy goes wrong.
Owner of the scripts and the workflow: Winuka. Server, Compose files and Caddy: Kalshan.

| What | Where |
|------|-------|
| Deploy script (health check, automatic rollback) | [infra/scripts/deploy.sh](../../infra/scripts/deploy.sh) |
| What CI may run on the server | [infra/scripts/ssh-entry.sh](../../infra/scripts/ssh-entry.sh) |
| Workflow (staging on merge, production on tag) | [.github/workflows/deploy.yml](../../.github/workflows/deploy.yml) |
| Release flow and image tags | [docs/ci-and-code-quality.md](../ci-and-code-quality.md#releases-and-deploys) |

## How a deploy works

1. CI passes on `main` (or on a `v1.2.3` tag) and has pushed the image to GHCR.
2. The **Deploy** workflow connects over SSH with the environment's own key. The server only runs
   `ssh-entry.sh`, which accepts `deploy <env> <tag>` and `backup <env>` for that key's environment.
3. `deploy.sh` pulls the image, starts the new backend (Flyway migrates on startup) and waits until
   `/actuator/health` answers 200.
4. If it does not become healthy, `deploy.sh` starts the previous version again (rollback) and the
   workflow fails. If even that fails, the workflow says so: see [Rollback failed](#rollback-failed).

Going back to an old image does **not** undo a Flyway migration. That is why every migration must
also work with the previous app version ([rules/backend.md](../rules/backend.md#database)).

## Server contract

`deploy.sh` and `backup.sh` only work when the server has this layout. Kalshan writes the Compose
files; the scripts check the contract and stop with a clear `contract: ...` message if something is missing.

```
/opt/agritech/                    (AGRITECH_HOME)
  scripts/                        copy of infra/scripts/ from main. Owned by root, NOT writable by "deploy"
  staging/
    compose.yaml                  Kalshan (infra/docker/compose.staging.yaml)
    .env                          secrets and settings, mode 600, owned by deploy. Never in Git
    .deploy/                      written by the scripts: last_good_tag, deploy.log, lock
  production/
    compose.yaml                  Kalshan (infra/docker/compose.prod.yaml)
    .env
    .deploy/
```

What `compose.yaml` must contain:

| Item | Rule |
|------|------|
| Project name | Top-level `name: agritech-staging` / `agritech-production`, so the two never share containers, networks or volumes |
| Service `backend` | `image: ghcr.io/shashindu007/agritech-backend:${BACKEND_TAG:?BACKEND_TAG is set by deploy.sh}`. No `build:`, no fixed tag, never `latest` |
| Backend port | `ports: ["127.0.0.1:${BACKEND_PORT}:8080"]`: only on localhost. Caddy proxies to it, and `deploy.sh` checks `http://127.0.0.1:$BACKEND_PORT/actuator/health` |
| Backend health | Keep the image's own `HEALTHCHECK` (do not override it with a weaker one): `up --wait` waits for it |
| Service `postgres` | `postgis/postgis:17-3.5`, database `agritech`, the init script from `infra/docker/postgres/init`, a named volume. `backup.sh` runs `pg_dump` in it |
| Service `valkey` | As in `compose.local.yaml`, with a password |
| `restart` | `unless-stopped` on every service |

What the environment's `.env` must contain (besides the app settings from `infra/docker/.env.example`):

| Key | Example | Used by |
|-----|---------|---------|
| `BACKEND_PORT` | `8080` production, `8081` staging (must differ on one VM) | deploy.sh, Compose, Caddy |
| `BACKUP_*` | see [backup-restore.md](backup-restore.md#settings) | backup.sh, restore.sh |

Do not put `BACKEND_TAG` in `.env`. `deploy.sh` sets it, so `docker compose up` without it fails
on purpose instead of starting some old version.

## First-time server setup (manual, once)

Run as an admin user on the server. Kalshan provides Docker, the folders and the Compose files.

```bash
# 1. A user only for deploys. It is in the docker group, which is as powerful as root,
#    so the deploy keys below must stay restricted and secret.
sudo adduser --disabled-password --gecos "" deploy
sudo usermod -aG docker deploy
sudo apt-get install -y curl util-linux age rclone   # flock is in util-linux

# 2. Scripts: copied from main, owned by root, so the deploy user cannot change what it is allowed to run
sudo install -d -o root -g root -m 755 /opt/agritech/scripts
sudo install -o root -g root -m 755 infra/scripts/*.sh /opt/agritech/scripts/

# 3. Environment folders: deploy may write the .deploy state, .env is readable only by deploy
sudo install -d -o deploy -g deploy -m 750 /opt/agritech/staging /opt/agritech/production
sudo -u deploy install -m 600 /dev/null /opt/agritech/production/.env   # then fill it in

# 4. GHCR login (as deploy). Token: classic PAT with only read:packages, from the team password manager.
sudo -iu deploy docker login ghcr.io -u <github-username> --password-stdin
```

Repeat step 2 whenever `infra/scripts/` changes on `main` (until it is automated, see follow-ups in the PR).

### Deploy keys (one per environment)

On your own computer, never on the server:

```bash
ssh-keygen -t ed25519 -N "" -C github-deploy-staging    -f deploy-staging
ssh-keygen -t ed25519 -N "" -C github-deploy-production -f deploy-production
```

On the server, `/home/deploy/.ssh/authorized_keys` (mode 600, owned by deploy). One line per key.
`restrict` turns off port forwarding, agent forwarding and terminals, and `command=` replaces
whatever the client asks with `ssh-entry.sh`:

```
command="/opt/agritech/scripts/ssh-entry.sh staging",restrict ssh-ed25519 AAAA... github-deploy-staging
command="/opt/agritech/scripts/ssh-entry.sh production",restrict ssh-ed25519 AAAA... github-deploy-production
```

A stolen staging key can therefore only deploy an existing image to staging, or start a staging backup.

### GitHub environments (repo admin)

**Settings -> Environments**, create `staging` and `production`. In each, add these
**environment secrets** (not repository secrets):

| Secret | Value |
|--------|-------|
| `SSH_HOST` | The server's IP or DNS name |
| `SSH_USER` | `deploy` |
| `SSH_PRIVATE_KEY` | Content of `deploy-staging` / `deploy-production` (the private key file) |
| `SSH_KNOWN_HOSTS` | Output of `ssh-keyscan -t ed25519 <host>`, **checked** against `sudo cat /etc/ssh/ssh_host_ed25519_key.pub` on the server |

Environment settings:

- `production`: **Required reviewers**: at least one maintainer other than the person releasing.
  **Deployment branches and tags**: selected tags only, pattern `v*.*.*`.
- `staging`: **Deployment branches and tags**: `main` only.

Then put the private key files in the team password manager (or delete them). Never commit or paste them.

### Turn on deploys (repo admin)

The Deploy job is skipped until the server is ready, so merges to `main` do not fail on missing
secrets. When the steps above are done: **Settings -> Secrets and variables -> Actions -> Variables**,
add the repository variable `DEPLOY_ENABLED` with the value `true`. Remove it (or set it to `false`)
to pause all deploys. The Plan job and dry runs keep running either way.

## Manual deploy and rollback

From GitHub (preferred: logged, uses the same checks):
**Actions -> Deploy -> Run workflow**, pick the environment and an existing tag, untick **dry_run**.
For a rollback, choose the previous version (the job summary of the last deploy shows it).
Production still waits for a reviewer.

On the server (when GitHub is down):

```bash
sudo -iu deploy /opt/agritech/scripts/deploy.sh production v1.2.2
cat /opt/agritech/production/.deploy/deploy.log      # history: time, tag, previous, result
```

## Troubleshooting

| Message | Cause and fix |
|---------|---------------|
| `contract: ... is missing` | The server layout above is incomplete. Ask Kalshan |
| `Host key verification failed` (workflow) | `SSH_KNOWN_HOSTS` does not match the server. If the server was rebuilt, scan and check the key again. Otherwise stop: it may not be our server |
| `rejected: this key may only act on ...` | The workflow used the wrong environment's key. Check the environment secrets |
| `another deploy, backup or restore ... is still running` | Wait. If nothing runs (`ps aux | grep -E 'deploy|backup|restore'`), the lock is freed automatically when the process is gone |
| `pull access denied` / `unauthorized` | The deploy user's GHCR token expired. Log in again (setup step 4) |
| `health check ... did not answer 200` | The new version did not start. The log lines printed above it (secrets masked) show why. Often: a missing `.env` value or a migration error |

### Rollback failed

The workflow ends with `rollback_failed` and the backend is down.

1. `sudo -iu deploy bash -c 'cd /opt/agritech/production && BACKEND_TAG=$(cat .deploy/last_good_tag) docker compose ps; BACKEND_TAG=$(cat .deploy/last_good_tag) docker compose logs --tail 200 backend'`
2. Most likely the new version ran a migration that the old version cannot work with. Do not edit
   the database by hand. Fix forward: release a new version that works, or restore the backup
   taken right before this deploy ([backup-restore.md](backup-restore.md#restore-drill)).
3. Tell the team in the group chat, and write down what happened afterwards.
