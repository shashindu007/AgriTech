# Runbook: set up the server and keep it running

Owner: Kalshan. Work Plan: Day 20, Wed 6 Jan 2027. Hosting decision: [ADR-008](../adr/0008-hosting.md).

This guide starts with nothing and ends with staging and production on the internet. After that, use only
[Everyday work](#everyday-work) and [When something is wrong](#when-something-is-wrong).

**State (30 Dec 2026):** there is no real server yet. Every command block here was run in this order on an ARM computer of
GitHub with Ubuntu 24.04, together with an update to a newer version, a new database password and a restart of Docker.
**Not tried yet:** the Oracle pages, DuckDNS and real certificates, Cloudflare, real email and photos, and `sudo reboot`.

## Rules

- **No secret in Git, chat or screenshots.** The repository is public. Passwords, tokens and keys go into the team
  password manager.
- **Change the server only through files in this repository** and a pull request. Only `.env` is written by hand.
- Do the steps in order, and staging before production. Every step ends with a check. Do not go on when it fails.
- The first line of each command block says who runs it: `ubuntu` (may use `sudo`), `deploy` (runs the app), or your own
  computer (on Windows use Git Bash). To become `deploy`: `sudo -iu deploy`. To go back: `exit`.

## What we build

| Part | Where | Open to the internet |
|------|-------|----------------------|
| Caddy (HTTPS) | On the server itself | Ports 80 and 443 |
| Staging: backend, database, cache | Docker, `/opt/agritech/staging` | No. Caddy uses `127.0.0.1:8081` |
| Production: backend, database, cache | Docker, `/opt/agritech/production` | No. Caddy uses `127.0.0.1:8080` |
| SSH | On the server itself | Port 22, only with a key |

The website itself is not on the server. Cloudflare Pages shows it and sends `/api` to Caddy.

## 1. Before the day

Most of the time is lost on accounts and keys, and none of this needs a server. Have all of it ready the day before.

| What | Who | Goes to |
|------|-----|---------|
| Oracle account with the free Ampere shape available ([ADR-008](../adr/0008-hosting.md)) | Kalshan | Password manager |
| An SSH key of each member: `ssh-keygen -t ed25519`. Only the `.pub` file is shared | All | - |
| Two names on [duckdns.org](https://www.duckdns.org), one for staging and one for production. Put them into `infra/caddy/Caddyfile` in a pull request | Kalshan | Git |
| A GitHub token (classic) that can only `read:packages` | Kalshan | Password manager |
| Two private R2 buckets for photos, and one token for each bucket ([uploads.md](../uploads.md#where-the-photos-are-kept)) | Gayash | Password manager |
| Email service: host, user, password, and a sender address that the service has confirmed | Kalshan, Gayash | Password manager |
| Sentry DSN of `agritech-api` | Gayash | Password manager |
| Two key pairs for push messages, one for each environment: `node infra/docker/make-push-keys.mjs`. Can stay empty | Winuka | Password manager |
| Keys and bucket for backups ([backup-restore.md](backup-restore.md#keys)) | Winuka | Password manager |
| The address of the staging and the production website ([open points](#open-points)) | Gayash | Here |
| **A backend image.** CI must be green on `main`, or nothing is published. Look at the [package page](https://github.com/shashindu007/AgriTech/pkgs/container/agritech-backend): a new `sha-...` tag for staging, `v1.0.0` for production | Winuka | - |

Then start **Actions > Server rehearsal** with the tag you will use. It shows that this image works with our files.

## 2. Create the server

In the [Oracle console](https://cloud.oracle.com), **Compute > Instances > Create instance**:

| Setting | Value |
|---------|-------|
| Image | Canonical Ubuntu 24.04, the normal one for ARM (`aarch64`), not "Minimal" |
| Shape | `VM.Standard.A1.Flex`, 2 OCPU, 12 GB memory (all that is free) |
| Network | A new network with a public subnet |
| SSH key | Paste your `.pub` file |
| Boot volume | 100 GB (200 GB in total are free) |

Then:

1. Give the server a **reserved** public IP address (Networking > IP management). It stays the same when the server has to be
   made again. Write it into the password manager.
2. Open the security list of the subnet and add two ingress rules: source `0.0.0.0/0`, TCP, port **80** and port **443**. Port
   22 is there already. It stays open for everybody, because deploys come from changing addresses of GitHub.

"Out of capacity": try again early in the morning. No server on 3 January means Plan B
([ADR-008](../adr/0008-hosting.md#options-considered)).

**Check:** `ssh ubuntu@<ip>` works, and `uname -m` on the server says `aarch64`.

## 3. Make the server safe

Keep this SSH window open until the end of the step. When a new window cannot sign in, you can still repair it here.

```bash
# ubuntu: updates and tools
sudo apt-get update
sudo apt-get -y upgrade
sudo apt-get -y install git curl fail2ban unattended-upgrades age rclone
```

`age` and `rclone` are for the backups.

Add the `.pub` line of the other members to `~/.ssh/authorized_keys`, one line each. Then allow only keys:

```bash
# ubuntu: SSH only with a key
sudo tee /etc/ssh/sshd_config.d/00-agritech.conf > /dev/null <<'END'
PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin no
END
sudo sshd -t
sudo systemctl reload ssh
sudo sshd -T | grep -E '^(passwordauthentication|kbdinteractiveauthentication|permitrootlogin) '
```

It must say `no` three times. **Open a second window and sign in** before you go on.

Security updates install themselves. When one needs a restart, it happens at 03:30 at night in Sri Lanka (22:00 UTC), after the
backup. The app comes back by itself.

```bash
# ubuntu: automatic security updates
sudo tee /etc/apt/apt.conf.d/52agritech > /dev/null <<'END'
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
Unattended-Upgrade::Automatic-Reboot "true";
Unattended-Upgrade::Automatic-Reboot-Time "22:00";
END
sudo systemctl enable --now fail2ban
```

Oracle's Ubuntu has a **second firewall inside the server**. It blocks 80 and 443 even when the console allows them. Do this
**before** Docker is installed, and never use `ufw` here: Oracle warns that the server may not start again.

```bash
# ubuntu: open ports 80 and 443
RULES=/etc/iptables/rules.v4
sudo test -e "$RULES.original" || sudo cp "$RULES" "$RULES.original"
sudo grep -q 'dports 80,443' "$RULES" || sudo sed -i \
  '/^-A INPUT -j REJECT/i -A INPUT -p tcp -m state --state NEW -m multiport --dports 80,443 -j ACCEPT' "$RULES"
sudo iptables-restore --test "$RULES"
sudo iptables-restore "$RULES"
sudo iptables -S INPUT
```

**Check:** the line with `80,443` stands **above** the line with `REJECT`, and `sudo fail2ban-client status sshd` shows a jail.

## 4. Docker, the `deploy` user and our files

The first block is from [Docker's own guide](https://docs.docker.com/engine/install/ubuntu/).

```bash
# ubuntu: install Docker
sudo apt-get -y install ca-certificates
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
sudo tee /etc/apt/sources.list.d/docker.sources > /dev/null <<END
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: $(. /etc/os-release && echo "$VERSION_CODENAME")
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
END
sudo apt-get update
sudo apt-get -y install docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
```

Docker keeps logs for ever unless we say otherwise, and a full disk stops the database:

```bash
# ubuntu: at most 5 files of 20 MB for each container
sudo tee /etc/docker/daemon.json > /dev/null <<'END'
{ "log-driver": "json-file", "log-opts": { "max-size": "20m", "max-file": "5" } }
END
sudo systemctl restart docker
```

The user `deploy` runs the app. It has no password and no `sudo`. It may use Docker, which is almost as powerful as
`root`, so only the deploy keys belong to it.

```bash
# ubuntu: the user that runs the app
sudo adduser --disabled-password --gecos "" deploy
sudo usermod -aG docker deploy
git clone https://github.com/shashindu007/AgriTech.git ~/AgriTech
```

<a id="copy-our-files"></a>Copy our files. Run this block again whenever one of them changed on `main`:

```bash
# ubuntu: copy our files to the server folders
cd ~/AgriTech
git pull --ff-only
sudo install -d -m 755 /opt/agritech /opt/agritech/scripts /opt/agritech/postgres-init
sudo install -d -o deploy -g deploy -m 750 /opt/agritech/staging /opt/agritech/production
sudo install -m 755 infra/docker/postgres/init/* /opt/agritech/postgres-init/
sudo install -m 755 infra/scripts/*.sh /opt/agritech/scripts/
sudo install -m 644 infra/docker/compose.staging.yaml /opt/agritech/staging/compose.yaml
sudo install -m 644 infra/docker/compose.prod.yaml /opt/agritech/production/compose.yaml
```

Our image is private, so `deploy` signs in once. Paste the GitHub token when it asks for the password:

```bash
# deploy: sign in to the image store
docker login ghcr.io -u <github-username>
```

**Check** (as `deploy`): `docker run --rm hello-world` prints "Hello from Docker!".

## 5. Staging

This makes the settings file with new random passwords. It never replaces a file that is already there: the database keeps the
passwords of its first start.

```bash
# ubuntu: settings of staging
ENVIRONMENT=staging PORT=8081
FILE=/opt/agritech/$ENVIRONMENT/.env
if sudo test -s "$FILE"; then echo "STOP: $FILE is already there"; else
sudo install -o deploy -g deploy -m 600 /dev/null "$FILE"
sudo tee "$FILE" > /dev/null <<END
BACKEND_PORT=$PORT
POSTGRES_PASSWORD=$(openssl rand -hex 24)
AGRITECH_MIGRATOR_PASSWORD=$(openssl rand -hex 24)
AGRITECH_APP_PASSWORD=$(openssl rand -hex 24)
VALKEY_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -hex 32)

# Address of the website of this environment, without / at the end
WEBSITE_URL=FILL-IN

# Photos (docs/uploads.md)
FILES_R2_BUCKET=FILL-IN
FILES_R2_ENDPOINT=FILL-IN
FILES_R2_ACCESS_KEY_ID=FILL-IN
FILES_R2_SECRET_ACCESS_KEY=FILL-IN

# Email (docs/accounts.md)
MAIL_HOST=FILL-IN
MAIL_PORT=587
MAIL_USERNAME=FILL-IN
MAIL_PASSWORD=FILL-IN
MAIL_FROM=FILL-IN

# Empty = off: errors to Sentry, push messages
SENTRY_DSN=
VAPID_PUBLIC_KEY=
VAPID_PRIVATE_KEY=

# Backups (docs/runbook/backup-restore.md). Needed on production
BACKUP_R2_ENDPOINT=
BACKUP_R2_BUCKET=
BACKUP_R2_ACCESS_KEY_ID=
BACKUP_R2_SECRET_ACCESS_KEY=
BACKUP_AGE_RECIPIENTS=
END
fi
```

1. Fill in the values: `sudo nano /opt/agritech/staging/.env`. Put a value with `$`, `#` or a space between single quotes.
2. `sudo grep -n FILL-IN /opt/agritech/staging/.env` must print nothing.
3. Copy the whole file into the password manager. The backup does not contain it.

Start it. Take the newest `sha-...` tag from the [package page](https://github.com/shashindu007/AgriTech/pkgs/container/agritech-backend):

```bash
# deploy: start staging
cd /opt/agritech/staging
export BACKEND_TAG=sha-1a2b3c4
docker compose config --quiet
docker compose pull --quiet
docker compose up -d --wait --wait-timeout 300
/opt/agritech/scripts/check-server.sh staging
```

**Check:** the last line is `RESULT: OK`. The first start takes about half a minute after the download.

## 6. Names and HTTPS

1. On [duckdns.org](https://www.duckdns.org), set the IP address of the server for both names.
2. On your computer, `nslookup <name>.duckdns.org` must show that address. Wait until it does: too many failed tries for a
   certificate block the name for some time.

The first block is from [Caddy's own guide](https://caddyserver.com/docs/install).

```bash
# ubuntu: install Caddy
sudo apt-get -y install debian-keyring debian-archive-keyring apt-transport-https curl
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo chmod o+r /usr/share/keyrings/caddy-stable-archive-keyring.gpg
sudo chmod o+r /etc/apt/sources.list.d/caddy-stable.list
sudo apt-get update
sudo apt-get -y install caddy
```

```bash
# ubuntu: use our Caddyfile
cd ~/AgriTech
if grep -n '^CHANGE-ME' infra/caddy/Caddyfile; then echo "STOP: the names are not in the Caddyfile"; else
caddy validate --config infra/caddy/Caddyfile --adapter caddyfile
sudo install -m 644 infra/caddy/Caddyfile /etc/caddy/Caddyfile
sudo systemctl reload caddy
fi
```

**Check** from your own computer, not from the server:

| Command | Must show |
|---------|-----------|
| `curl -i https://<staging-name>.duckdns.org/health` | `200` and `{"status":"UP"}` |
| `curl -I http://<staging-name>.duckdns.org/health` | `308`, to the `https` address |
| `curl -m 5 http://<ip>:8081/health` | No answer. The same for the ports 8080, 5432 and 6379 |

The production name answers `502` until step 8. That is right. No certificate: `journalctl -u caddy -n 50 --no-pager`.

## 7. Connect the website (with Gayash)

1. Cloudflare > `agritech-connect` > Settings > Variables and secrets > **Preview**: `API_ORIGIN` =
   `https://<staging-name>.duckdns.org`.
2. Deploy the website again. A changed variable works only from the next deployment.
3. Make the first administrator of staging, with an account made on the staging website. The SQL is in
   [accounts.md](../accounts.md#the-first-administrator). Open the database as `deploy`:
   `docker exec -it agritech-staging-postgres-1 psql -U postgres -d agritech`

**Check** on the staging website, with made-up data only. `check-server.sh` cannot see these:

- [ ] Register, sign in, reload the page: still signed in
- [ ] "Forgot password": the email arrives, and its link opens the staging website
- [ ] Add a photo to a crop, and see it again after a reload
- [ ] The weather of a district shows a forecast with its time
- [ ] The website at phone size, in Sinhala and English

## 8. Production

Start only when staging passed every check. Production runs only a released version (`v1.0.0`).

1. Run the settings block of [step 5](#5-staging) with `ENVIRONMENT=production PORT=8080` in its second line, and fill in the
   values of production. **Use no key, bucket or password of staging.**
2. Start it:

   ```bash
   # deploy: start production
   cd /opt/agritech/production
   export BACKEND_TAG=v1.0.0
   docker compose config --quiet
   docker compose pull --quiet
   docker compose up -d --wait --wait-timeout 300
   /opt/agritech/scripts/check-server.sh production
   ```

3. Do the checks of [step 6](#6-names-and-https) with the production name.
4. Do [step 7](#7-connect-the-website-with-gayash) for **Production** in Cloudflare. Use one account with the name "Test
   Farmer" for the checks, and put nothing on the market with it.
5. Hand over (next section). Real users come only after a backup worked and was restored once.
6. Restart the whole server once: `sudo reboot`. After 2 minutes both environments must pass `check-server.sh` without any help.

### Hand over

| What | Who | Guide |
|------|-----|-------|
| Deploy script, deploy keys, automatic deploys | Winuka | `deploy.md`, not on `main` yet |
| Nightly backup and the first restore drill | Winuka | [backup-restore.md](backup-restore.md#server-setup-manual-once) |
| Metrics, logs and alert emails on the server | Gayash | [metrics.md](../monitoring/metrics.md#on-the-server-when-it-exists), [monitoring.md](monitoring.md) |
| Uptime checks of `/health` for both names | Gayash | [monitoring.md](monitoring.md) |

## Everyday work

The examples use production. For staging, write `staging` in place of `production`.

### Look and restart

These commands work for `deploy` in every folder:

| I want to | Command |
|-----------|---------|
| See what runs | `docker ps` |
| Check everything (changes nothing) | `/opt/agritech/scripts/check-server.sh production` |
| Read the last log lines | `docker logs --tail 100 agritech-production-backend-1` |
| Follow the log | `docker logs -f --tail 20 agritech-production-backend-1` |
| Restart the backend (about half a minute without an answer) | `docker restart agritech-production-backend-1` |
| Open the database | `docker exec -it agritech-production-postgres-1 psql -U postgres -d agritech` |
| See memory and disk | `docker stats --no-stream`, `df -h /`, `docker system df` |

Logs can contain things about users. Never paste them into a public issue or pull request.

### Commands with `docker compose`

They need the version, and stop with "BACKEND_TAG is set by deploy.sh" without it. Set the one that runs now:

```bash
# deploy: work with the version that runs now
cd /opt/agritech/production
export BACKEND_TAG="$(docker inspect -f '{{.Config.Image}}' agritech-production-backend-1 | sed 's/.*://')"
echo "$BACKEND_TAG"
docker compose ps
```

**Never use `docker compose down -v` or `docker volume rm` here.** They delete the database.

### New version, or back to the old one

Use the deploy workflow when it is on. By hand:

1. Production: make a backup first (as `ubuntu`): `sudo systemctl start agritech-backup@production.service`
2. Write down the version that runs now (block above).
3. `export BACKEND_TAG=<new version>`, then the last three commands of the start block in [step 8](#8-production).
4. It does not start: do the same with the old version. **The database does not go back**: changes of Flyway stay. Our migrations
   must work with the version before ([rules/backend.md](../rules/backend.md#database)).

### Change a setting or a secret

1. Change it in `.env` (`sudo nano`) and in the password manager.
2. As `deploy`: the block above, then `docker compose up -d --wait`. A plain `docker restart` does **not** read `.env` again.
   Users get no answer for about half a minute.

| Secret | Also know |
|--------|-----------|
| `AGRITECH_APP_PASSWORD`, `AGRITECH_MIGRATOR_PASSWORD`, `POSTGRES_PASSWORD` | The database must know it first. Open the database, type `\password agritech_app` (or `agritech_migrator`, `postgres`), then change `.env` |
| `JWT_SECRET` | Open pages get a new token by themselves. At least 32 characters |
| `VAPID_*` | With a new pair, everybody has to switch push messages on again |
| GitHub token | Not in `.env`: `docker login` again (step 4) |

A secret was seen by somebody else: change it **first**, then look for the reason.

### After a merge that changes `infra/`

[Copy our files](#copy-our-files). Then:

- Compose file: the block above, and `docker compose up -d --wait`
- `Caddyfile`: the second Caddy block of [step 6](#6-names-and-https)

### Once a week (ops duty)

- [ ] `check-server.sh` for both environments
- [ ] `df -h /` shows more than 20 % free. Old images: `docker image prune -a` (it keeps what runs)
- [ ] `sudo apt-get update && sudo apt-get -y upgrade`. Docker and Caddy do not update themselves. A new Docker restarts the app
- [ ] Oracle can take back a free server that does almost nothing for 7 days (CPU, network **and** memory all below 20 %). Our
      memory should be above that. Look at the numbers after the first week

## When something is wrong

First run `check-server.sh`: the `FAIL` lines say where to look.

| What you see | Likely reason, and what to do |
|--------------|-------------------------------|
| The website says "The server is not available yet" | `API_ORIGIN` is missing in Cloudflare, or the website was not deployed after it was set |
| `502` from Caddy | The backend does not run. `docker ps -a`, then its log |
| No answer from outside, but `curl http://127.0.0.1:8080/health` works on the server | Port 80 or 443 is closed: the security list (step 2) or the rules inside the server (step 3) |
| No answer in Docker after `iptables-restore` | It removed the rules of Docker. `sudo systemctl restart docker` |
| `set ... in .env` | This value is missing in `.env` |
| `unauthorized` or `denied` at `pull` | The GitHub token ended: `docker login` again |
| `manifest unknown` at `pull` | This version was never published. Look at CI and at the package page |
| `password authentication failed` in the backend log | The password in `.env` is not the one in the database: [change a secret](#change-a-setting-or-a-secret) |
| The database starts and stops again and again | Read its log first. **Do not delete the volume** |
| The backend was stopped for using too much memory | `docker restart`, look at the memory graph, tell the team |
| `exec format error` | The image is for another CPU. Only `arm64` images run here |
| Certificate problem | `journalctl -u caddy -n 50`. DuckDNS must show the right address, and port 80 must be open |

### The server is gone

Users see an error, and data since the last backup is lost. Tell the team first.

1. Steps 2 to 4 with a new server. Move the reserved IP address to it: the names keep working.
2. Put the `.env` files back from the password manager. **Do not make new ones.**
3. Follow [Real recovery](backup-restore.md#real-recovery-the-live-database-is-lost-or-broken).
4. Step 6, then the checks of steps 7 and 8.

### Who to call

Phone numbers are in the password manager, not here.

| Topic | First | Then |
|-------|-------|------|
| Server, Docker, HTTPS, firewall, email | Kalshan | Winuka |
| Deploys, CI, images, backups | Winuka | Kalshan |
| Website hosting, Cloudflare, R2, monitoring, Sentry | Gayash | Kalshan |

## Open points

| What | Why it matters | Who |
|------|----------------|-----|
| **The production website changes with every merge, the production server only with a version tag.** `agritech-connect.pages.dev` is built from `main` | The website can ask for something that the server does not have yet. Idea: Cloudflare builds production from a branch `release`. Then `main` has its own address, which is our staging website | Gayash, before 6 January |
| The server answers everybody who knows its address, not only Cloudflare | Somebody can write their own `X-Client-Ip` and get around some limits ([security.md](../security.md#limits)). Idea: a secret header from the Cloudflare function that Caddy checks | Gayash, Kalshan |
| The deploy script and workflow are not on `main` | Until then a new version is started by hand | Winuka |
| Prometheus cannot reach the backends on the server yet | They need one shared Docker network ([metrics.md](../monitoring/metrics.md#on-the-server-when-it-exists)) | Gayash, Kalshan |
