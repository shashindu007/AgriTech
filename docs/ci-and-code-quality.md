# CI and code quality

Every pull request to `main` runs [`.github/workflows/ci.yml`](../.github/workflows/ci.yml).
A PR can only be merged when the **CI result** check is green and one teammate has approved it.

## What runs

| Job          | Runs when                          | Steps |
|--------------|------------------------------------|-------|
| Backend      | `backend/**` changed (always on `main` and version tags) | format check, compile, tests (Testcontainers), JaCoCo coverage + [coverage gate](#coverage-gate), SonarQube analysis + quality gate |
| Frontend     | `frontend/**` changed (always on `main` and version tags) | `npm ci`, lint, type check, tests + coverage, build, SonarQube analysis + quality gate |
| Backend image | after Backend passed           | builds the `linux/arm64` image, checks that Java starts in it and scans it with Trivy ([Security scans](#security-scans)). Pushes it to GHCR only on `main` and version tags, and only after the scan passed ([Image and releases](#image-and-releases)) |
| Secret scan  | always                             | gitleaks: the PR's commits (on PRs) or the whole history (on `main` and tags) |
| Config scan  | always                             | Trivy: misconfigurations in the Dockerfiles |
| CI result    | always                             | fails if any job above failed. This is the required status check |

After CI passes on `main` or a version tag, the **Deploy** workflow deploys the image
([Releases and deploys](#releases-and-deploys)).

Dependabot ([`.github/dependabot.yml`](../.github/dependabot.yml)) opens weekly PRs for Maven, npm,
Docker base images and GitHub Actions updates. Treat them like any other PR: review, wait for green CI,
squash and merge. Merge security fixes quickly: the image scan fails CI once a fixed CRITICAL
vulnerability is known, even for PRs that did not change anything.

## Run the same checks before you push

Backend (`cd backend`):

| Command | What it does |
|---------|--------------|
| `./mvnw spring-javaformat:apply` | Formats the code. Run this if CI says "Formatting violations found" |
| `./mvnw verify` | Everything CI runs except Sonar (needs Docker for the integration tests) |
| `./mvnw test -Dtest=ModularityTests` | Quick module-boundary check, no Docker needed |

Coverage report: `backend/target/site/jacoco/index.html`.

Frontend (`cd frontend`):

| Command | What it does |
|---------|--------------|
| `npm run lint` | ESLint. Warnings fail CI, so keep it at zero |
| `npm run typecheck` | TypeScript check |
| `npm test` / `npm run test:watch` | Vitest, once / in watch mode |
| `npm run test:coverage` | Tests + coverage report in `frontend/coverage/` |

Tests live next to the code they test: `Something.tsx` -> `Something.test.tsx`.

IDE support: install **SonarQube for IDE** (VS Code / IntelliJ) and connect it to the SonarQube Cloud
project ("connected mode"). You will see the same issues while you type.

## Coverage gate

`./mvnw verify` (locally and in CI) fails when less than **75 % of the lines** are covered by tests
([rules/backend.md](rules/backend.md#tests)). It is checked twice, both in `backend/pom.xml`:

- for the whole backend (without `AgritechConnectApplication`, as in Sonar), and
- for each module on its own (`check-accounts`, `check-farms`, ...), so a well-tested module cannot
  hide an untested one. A module without classes yet passes.

A failure looks like this. The name in brackets is the module that is too low:

```
[WARNING] Rule violated for bundle agritech-connect: lines covered ratio is 0.62, but expected minimum is 0.75
[ERROR] Failed to execute goal org.jacoco:jacoco-maven-plugin:0.8.15:check (check-farms) ...
```

Fix it by writing tests for the lines that are red in `backend/target/site/jacoco/index.html`
(in CI: download the `backend-test-reports` artifact of the failed run). Never lower the limit or
exclude code to get a PR through. 75 % is the floor for a whole module; Sonar's quality gate
still asks for 80 % on the new lines of each PR.

## Image and releases

The **Backend image** job builds [backend/Dockerfile](../backend/Dockerfile) for `linux/arm64`
(the Oracle Ampere server). Maven runs natively on the CI runner; only the final stage is arm64, so the
build stays fast.

| Event | Pushed to GHCR? | Tags on `ghcr.io/shashindu007/agritech-backend` |
|-------|-----------------|------------------------------------------------|
| Pull request | No, only built and smoke-tested | - |
| Merge to `main` | Yes | `sha-1a2b3c4` (the commit), `main` (the newest `main` build) |
| Version tag `v1.2.3` | Yes | `v1.2.3`, `sha-1a2b3c4` |

- There is no `latest` tag. Deploy a version tag (production) or a `sha-` tag (staging), so you always
  know which code runs and can go back to the one before.
- The image is pushed only after the backend tests, the coverage gate, the Sonar quality gate and the
  Trivy image scan passed. The job builds the image locally first, tests and scans it, then pushes the
  same layers (from the build cache).
- Pushed images come with provenance and an SBOM (list of the libraries inside).

Release a version (maintainers only, from an up-to-date `main` with a green CI):

```bash
git checkout main && git pull
git tag v0.1.0
git push origin v0.1.0
```

Then check the **Backend image** job of that run: its summary lists the pushed tags and the digest.
How the server pulls the image: [infra/README.md](../infra/README.md#backend-image-in-ghcr-for-the-ampere-server).

Build the same image on your computer (Docker Desktop):

```bash
docker buildx build --platform linux/arm64 -t agritech-backend:arm64 --load backend
docker run --rm --platform linux/arm64 --entrypoint java agritech-backend:arm64 -version
```

## Security scans

| Scan | Fails CI when | Reported only | Accept a finding |
|------|---------------|---------------|------------------|
| Trivy image (Backend image job) | a **CRITICAL** vulnerability that has a fixed version | every HIGH and CRITICAL, in the job summary | [`.trivyignore.yaml`](../.trivyignore.yaml) |
| Trivy config (Config scan job) | a HIGH or CRITICAL Dockerfile misconfiguration | - | [`.trivyignore.yaml`](../.trivyignore.yaml) |
| gitleaks (Secret scan job) | any secret in the scanned commits (values are redacted in the log) | - | [`.gitleaks.toml`](../.gitleaks.toml) |

- **Image scan failed:** update the library or base image (usually by merging the Dependabot PR), do
  not ignore it. Only when no fix can be used yet, add an entry to `.trivyignore.yaml` with a
  `statement` (why, who accepted it) and an `expired_at` at most 3 months away, in a reviewed PR.
- **Secret found:** the secret is already exposed, even on a branch. Rotate it first (new password or
  token), then remove it from the commits. Never add it to the allowlist.
- Trivy does not check Compose files or workflows. actionlint (below) and review cover those.
- Results go to the job summary, not to the GitHub **Security** tab: code scanning (SARIF upload) and
  GitHub's own secret scanning and push protection are not available for a private repository owned by
  a personal account. If the repository moves to an organization with GitHub Code Security / Secret
  Protection, turn them on (Settings -> Advanced Security) and keep gitleaks as a second check.
- The scanners run from Docker images pinned by digest (`TRIVY_IMAGE`, `GITLEAKS_IMAGE` at the top of
  `ci.yml`). Dependabot cannot see them: update them by hand every few months.

Check workflow files before pushing them (Docker):

```bash
docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:1.7.12
docker run --rm -v "$PWD:/mnt" -w /mnt koalaman/shellcheck:stable -x -P SCRIPTDIR infra/scripts/*.sh
```

## Releases and deploys

[`.github/workflows/deploy.yml`](../.github/workflows/deploy.yml) deploys the image that CI pushed.
How the server side works: [runbook/deploy.md](runbook/deploy.md).

| When | Goes to | Image tag | Approval |
|------|---------|-----------|----------|
| CI green after a merge to `main` | staging | `sha-1a2b3c4` | none |
| CI green after pushing tag `v1.2.3` | production (backup first) | `v1.2.3` | a reviewer of the `production` environment |
| Actions -> Deploy -> Run workflow | the environment you pick | an existing tag | same as above |

A failed or cancelled CI run never deploys. If the new version does not become healthy, the server
goes back to the previous version by itself and the workflow fails.

Release flow:

1. Merge to `main`; check the change on staging (the Deploy run's summary shows the tag).
2. Tag that commit: `git checkout main && git pull && git tag v1.2.3 && git push origin v1.2.3`.
3. A reviewer approves the production deploy in the Actions run.

Rollback (one step): **Actions -> Deploy -> Run workflow**, environment `production`, tag = the previous
version (shown as "Previous" in the last deploy's summary), untick `dry_run`. Leave `dry_run` ticked
to only check that the tag exists, without touching the server.

Rolling back the image does not roll back the database, so migrations must stay compatible with the
previous version ([rules/backend.md](rules/backend.md#database)).

## Quality gate

Both projects use the **Sonar way** quality gate. It only checks *new code*, so a PR fails when it adds:

- any new issue (bug, vulnerability, code smell)
- a security hotspot that nobody reviewed
- less than **80 % coverage** on new lines
- more than **3 % duplicated** lines

If the gate fails, open the SonarQube link in the CI log, fix the issues and push again. If an issue
is a false positive, mark it as such in SonarQube with a one-line reason, and tell the reviewer.
Do not lower the gate to get a PR through.

## One-time setup (repo admin)

SonarQube Cloud is free for this private repo up to 50k lines of code.

1. Sign in at <https://sonarcloud.io> with GitHub and import the `shashindu007` account as an
   organization (free plan). The organization key must be `shashindu007`. If it is different,
   change `sonar.organization` in `backend/pom.xml` and `frontend/sonar-project.properties`.
2. **Analyze new project** -> select `AgriTech` -> choose **monorepo** setup and create two projects:
   - `shashindu007_AgriTech-backend`
   - `shashindu007_AgriTech-frontend`
3. In each project: **Administration -> Analysis Method** -> turn **off** Automatic Analysis.
   CI runs the analysis; both at once makes the CI analysis fail.
4. In each project: **Administration -> New Code** -> **Previous version**.
   The project version stays the same for now, so all code counts as new code and must pass the gate.
5. **My Account -> Security** -> generate a token. In GitHub: **Settings -> Secrets and variables ->
   Actions -> New repository secret**, name `SONAR_TOKEN`. Until it exists, CI skips SonarQube with
   a warning instead of failing.
6. Re-run CI on `main` (Actions -> CI -> Run workflow) to create the first baseline.

Branch protection (**Settings -> Rules -> Rulesets -> New branch ruleset**):

1. Name `protect-main`, enforcement **Active**, target **Default branch**. Bypass list: empty
   (admins follow the same rules).
2. Turn on:
   - **Restrict deletions** and **Block force pushes**
   - **Require linear history**
   - **Require a pull request before merging**: 1 required approval, **Dismiss stale pull request
     approvals when new commits are pushed**, **Require conversation resolution before merging**,
     allowed merge method **Squash** only
   - **Require status checks to pass**: add **CI result** (it covers every other job, also the skipped
     ones). Turn on **Require branches to be up to date before merging**
3. **Settings -> General -> Pull Requests**: allow only **squash merging**, and turn on
   **Automatically delete head branches**.
4. **Settings -> Advanced Security** (or "Code security"): turn on **Dependabot alerts** and
   **Dependabot security updates**. Secret scanning and push protection: on, if the plan offers them
   ([Security scans](#security-scans)).

Backend image (GHCR):

1. Nothing to create: the workflow logs in with its own `GITHUB_TOKEN`. The first push to `main` creates
   the package `agritech-backend` under the account, linked to this repository. Leave it **private**.
2. **Settings -> Rules -> Rulesets -> New tag ruleset**: name `protect-version-tags`, target pattern
   `v*`, turn on **Restrict creations**, **Restrict updates**, **Restrict deletions** and **Block force
   pushes**; add the maintainers (or the Maintain/Admin role) to the bypass list. So only they can
   release a version, and nobody can move a released tag.
3. For the server: a token with only `read:packages` (see [infra/README.md](../infra/README.md#backend-image-in-ghcr-for-the-ampere-server)).

Deploys: GitHub environments `staging` and `production` with their secrets and the production
reviewers, see [runbook/deploy.md](runbook/deploy.md#github-environments-repo-admin).
