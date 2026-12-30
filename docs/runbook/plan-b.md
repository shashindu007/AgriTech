# Plan B: hosting without the Oracle Ampere server

Owner: Kalshan. The team decides on **Sun 3 Jan 2027**. Main plan: [server-setup.md](server-setup.md). Background:
[ADR-008](../adr/0008-hosting.md).

Plan B starts when there is still no Ampere server on 3 January. The pilot begins on 7 January and cannot run on laptops.

**State (30 Dec 2026):** this is a proposal, the team has not accepted it yet. Limits and prices were read on this day on the
pages of each company ([sources](#sources)). Free offers change: look again before you decide.

## The short answer

| Order | Option | Use it when |
|-------|--------|-------------|
| 1 | [One ARM server at Azure, with the student credit](#option-1-azure-for-students) | Somebody in the team is a full-time university student, 18 or older |
| 2 | [Two free Oracle Micro servers](#option-2-two-oracle-micro-servers) | Nobody is a student |
| 3 | [Neon + Upstash](#option-3-neon-and-upstash) (the old Plan B) | Only for a demo of less than two weeks |
| - | [Google Cloud Run](#why-not-google-cloud-run) (in the Work Plan) | Not without a payment card |

**Do this now, not on 3 January:** the student checks if they can open "Azure for Students". It costs nothing, needs no card, and
shows if option 1 is possible. The 12 months of the credit start at that moment.

## Compare

| | 1. Azure student | 2. Two Micros | 3. Neon + Upstash + Micro |
|---|---|---|---|
| Payment card | No | No | Not mentioned for the free plans |
| Money | 100 USD credit, about 42 USD a month | Free | Free |
| Runs for | About 2 months | No time limit | **About 17 days a month**, then the database stops |
| CPU type | ARM, like our tested image | AMD: CI has to build a second image | AMD: CI has to build a second image |
| Our files | Unchanged | Two small extra Compose files | Changed Compose files and database script |
| Staging | Yes, beside production | No room | A second project |
| Our backup scripts | Work | Work, on the data server | Do not work, they need our own database container |
| Monitoring | Only a part fits | No room. Sentry and uptime checks still work | No room. Sentry and uptime checks still work |
| Work before the first deploy | About as much as the main plan | One pull request first | Two pull requests first |
| Biggest risk | One person's account; the credit ends | Slow; Oracle can take back an idle server | It stops in the middle of the month |

## Option 1: Azure for Students

One server with the same CPU type as the Ampere server. The image, the Compose files and nearly the whole runbook stay the same.

**The offer:** 100 USD for 12 months without a card, for full-time university students from 18 years. Azure checks the email address of
the university. When the credit is used up, Azure switches the server off; it does not cost money.

**The server:** `Standard_B2ps_v2`, 2 ARM CPUs and 8 GB.

| Each month, Central India (Pune) | USD |
|---|---|
| Server, 0.0448 an hour | 32.70 |
| Disk, 64 GB standard SSD (E6) | 5.28 |
| Fixed public IP address | 3.65 |
| **Together** | **about 42** |

In Singapore the same is about 70 USD. The student offer can allow only some regions: try Central India first.

### Steps

Follow [server-setup.md](server-setup.md) with these changes:

| Step there | On Azure |
|------------|----------|
| 2. Create the server | Image **Ubuntu Server 24.04 LTS, Arm64**. Size `B2ps_v2`. User name **`ubuntu`**, sign in with an SSH key. Disk 64 GB, standard SSD. A **static** public IP. In the network security group allow the ports 22, 80 and 443 |
| 3. Make the server safe | Leave out the block "open ports 80 and 443": that second firewall exists only on Oracle's Ubuntu |
| 4 to 8 | No change |
| Hand over: monitoring | 8 GB is enough for production and staging, but not for all of the monitoring too. Start without it, then look at `docker stats` |

Also:

1. Cost Management > Budgets: an email at 50 and at 80 USD.
2. Do not change the subscription to "pay as you go". After that, Azure asks for money.
3. Write the day when the credit ends into the team calendar, and [move](#move-to-the-ampere-server-later) before it.

## Option 2: two Oracle Micro servers

Oracle gives two small AMD servers (`VM.Standard.E2.1.Micro`) for free, each with 1 GB memory and 1/8 OCPU. That is a
quarter of a normal virtual CPU, and it may use more when there is room. In November there was room for them in our region
([ADR-008](../adr/0008-hosting.md)). One is too small for everything, but two are enough for **production only**:

| Server | Runs | Open to the internet |
|--------|------|----------------------|
| App server | Caddy and the backend | 80, 443, SSH |
| Data server | PostgreSQL, Valkey, the nightly backup | SSH. The database only for the app server |

### Does the backend fit?

Tried on 30 December on a GitHub computer (AMD), with an empty database on another address:

| Memory | CPU | Java settings | Start | Most memory |
|--------|-----|---------------|-------|-------------|
| 1 GB | 2 | As on staging | 16 s | 596 MB |
| 600 MB | 2 | As on staging | 15 s | 597 MB, no room left |
| 600 MB | 2 | Small | 13 s | 524 MB |
| 600 MB | **1/4** (a Micro that gets nothing extra) | Small | 59 s | 536 MB |

In the last row, 600 requests with 10 at the same time all worked: half were faster than 0.2 seconds, and 95 % faster than 0.6. Sign-in took 1.5
seconds. PostgreSQL used about 70 MB, Valkey 5 MB. The CPU of a real Micro is older, so expect it to be slower. It is enough for a small
pilot, not for a big event.

### Before the day: one pull request

1. CI also builds and pushes the backend image for `linux/amd64` ([ci.yml](../../.github/workflows/ci.yml), job "Backend image").
2. Two files in `infra/docker`. They were used in the test above:

   ```yaml
   # compose.small-data.yaml: on the data server, together with compose.prod.yaml
   services:
     postgres:
       # On AMD the official image is newer than ours (docs: infra/README.md, "The database image"). Add the digest.
       image: postgis/postgis:17-3.5-alpine
       mem_limit: 512m
       ports: ["${DATA_SERVER_IP:?private IP of the data server}:5432:5432"]
     valkey:
       mem_limit: 100m
       ports: ["${DATA_SERVER_IP}:6379:6379"]
   ```

   ```yaml
   # compose.small-app.yaml: on the app server, together with compose.prod.yaml
   services:
     backend:
       mem_limit: 600m
       memswap_limit: 2g
       depends_on: !reset {}
       # The backend looks for "postgres" and "valkey": they are on the other server now
       extra_hosts: ["postgres:${DATA_SERVER_IP:?private IP of the data server}", "valkey:${DATA_SERVER_IP}"]
       environment:
         JAVA_TOOL_OPTIONS: >-
           -XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError
       healthcheck:
         start_period: 300s
   ```

   The line `image:` was not part of the test; the test used our normal image.

### Steps

1. Make **both** servers with step 2 of [server-setup.md](server-setup.md#2-create-the-server): shape `VM.Standard.E2.1.Micro`, normal Ubuntu
   24.04 (not ARM), 50 GB disk each, in the **same** subnet. Only the app server needs the ports 80 and 443.
2. In the security list, allow TCP 5432 and 6379 with the source `<private IP of the app server>/32`. **Never `0.0.0.0/0`.**
3. Steps 3 and 4 of the runbook on both servers. Then 2 GB of swap on both, so that a short peak does not stop a program:

   ```bash
   # ubuntu: 2 GB swap
   sudo fallocate -l 2G /swapfile
   sudo chmod 600 /swapfile
   sudo mkswap /swapfile
   sudo swapon /swapfile
   echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
   ```

4. Make the `.env` of production once (step 8 of the runbook). Add `DATA_SERVER_IP=<private IP>`. Put the same file on both servers, and
   the two extra Compose files beside `compose.yaml`.
5. Start the data server first:

   ```bash
   # deploy, on the data server
   cd /opt/agritech/production
   export BACKEND_TAG=v1.0.0
   docker compose -f compose.yaml -f compose.small-data.yaml up -d --wait postgres valkey
   ```

6. Then the app server:

   ```bash
   # deploy, on the app server
   cd /opt/agritech/production
   export BACKEND_TAG=v1.0.0
   docker compose -f compose.yaml -f compose.small-app.yaml up -d --wait --wait-timeout 600 backend
   ```

7. Step 6 (HTTPS) on the app server, without the staging name in the Caddyfile. The backup timer runs on the data server.

**Check:** `curl http://127.0.0.1:8080/health` says `UP` on the app server. From your own computer the ports 5432 and 6379 of the data server do not
answer. `check-server.sh` does not fit here: it expects everything on one server.

**Know before you choose it:**

- There is no staging. Every version is tried on a laptop first (`compose.local.yaml`, profile `app`).
- Oracle can take back a Micro that stays below 20 % CPU and 20 % network for 7 days. The data server will often be that idle. So the nightly
  backup to R2 must work **before** the first real user.
- The deploy script (Winuka) has to use the extra Compose file.

## Option 3: Neon and Upstash

ADR-008 chose this in November. With today's limits it does not carry a whole month:

- **Neon** gives 100 hours of a full CPU unit each month. The smallest size uses a quarter of it, so that is **400 hours, about 17 days**. Then the
  database stops until the next billing period. It saves hours only when nobody asks for 5 minutes. Our app never rests that long: the health check
  asks every 10 seconds, and the email job every minute.
- Started on 6 January, it would stop around **22 January**.
- **Upstash** gives 500,000 commands a month. The health check alone needs about 260,000 (one every 10 seconds), and every request of a
  user needs some more.
- The database would be in Singapore (Neon has no region in India) and the Micro in Mumbai. Every question to the database crosses that distance.

If we still need it, for example for a demo, this has to change first:

| What | Why |
|------|-----|
| `01-roles-and-schema.sh`: after the two `CREATE ROLE` lines add `GRANT agritech_migrator, agritech_app TO CURRENT_USER WITH INHERIT TRUE, SET TRUE;` | Nobody gets full administrator rights at Neon. Tried on a local PostgreSQL 18 with such a user: our script stops with `must be able to SET ROLE`, and works with this line |
| `DB_URL` from `.env`, with `sslmode=require`, and the **direct** address, not the one with `-pooler` | `compose.prod.yaml` has a fixed address. Neon says to use the direct one for migrations |
| `SPRING_DATA_REDIS_SSL_ENABLED=true` and the address of Upstash | The backend speaks to Valkey without encryption today |
| A new backup script | Ours runs `pg_dump` inside our own database container |
| A `linux/amd64` image | As in option 2 |

## Why not Google Cloud Run

- It needs a billing account, and so a payment card. The team has none.
- Normally it gives the program CPU only while a request is running. Reminders, weather alerts and emails run between requests, so they would
  stop. The setting for programs that always run has 240,000 free CPU seconds a month: less than 3 days.

## Decide on 3 January

1. An Ampere server exists: use [server-setup.md](server-setup.md). Stop here.
2. Is the Azure student account open? Option 1.
3. If not: option 2. Its pull request must be merged by 4 January.
4. Write the decision into [ADR-008](../adr/0008-hosting.md), with the date and who decided.

| Until | Who | What |
|-------|-----|------|
| 31 Dec | All | Is somebody a full-time student? Open the Azure account |
| Every day | Kalshan | Try for the Ampere server early in the morning |
| 3 Jan | All | Decide |
| 4 Jan | Kalshan, Winuka | Only for option 2: the pull request |
| 6 Jan | All | Set up the server with the runbook |

## Move to the Ampere server later

This works from option 1 and 2. Users get no answer for some minutes, so choose the evening and tell them before.

1. Set up the Ampere server with steps 2 to 5 of the runbook. Test it with staging.
2. Copy the production `.env` from the password manager.
3. Stop the old backend, so that nobody can write any more: `docker stop agritech-production-backend-1`.
4. Make a last backup on the old server, then follow [Real recovery](backup-restore.md#real-recovery-the-live-database-is-lost-or-broken) on
   the new one. Photos stay in R2.
5. Set the new IP address on DuckDNS. The names stay, so Cloudflare does not change.
6. Keep the old server for a week, stopped. Then delete it.

## Sources

Read on 30 December 2026:
[Oracle Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm),
[Azure for Students](https://azure.microsoft.com/en-us/free/students) and [who can get it](https://learn.microsoft.com/en-us/azure/education-hub/about-azure-for-students),
[Azure prices](https://azure.microsoft.com/en-us/pricing/calculator/) (from the public price list, without tax),
[Neon plans](https://neon.com/docs/introduction/plans), [Neon regions](https://neon.com/docs/introduction/regions),
[Neon connections](https://neon.com/docs/connect/connection-pooling),
[Upstash prices](https://upstash.com/pricing/redis),
[Cloud Run prices](https://cloud.google.com/run/pricing) and [Google's free tier](https://docs.cloud.google.com/free/docs/free-cloud-features).

**Not tried:** a real Azure or Micro server, the Azure student sign-up, Neon and Upstash themselves.
