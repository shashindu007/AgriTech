# CI and code quality

Every pull request to `main` runs [`.github/workflows/ci.yml`](../.github/workflows/ci.yml).
A PR can only be merged when the **CI result** check is green and one teammate has approved it.

## What runs

| Job          | Runs when                          | Steps |
|--------------|------------------------------------|-------|
| Backend      | `backend/**` changed (always on `main`) | format check, compile, tests (Testcontainers), JaCoCo coverage, SonarQube analysis + quality gate |
| Frontend     | `frontend/**` changed (always on `main`) | `npm ci`, lint, type check, tests + coverage, build, SonarQube analysis + quality gate |
| CI result    | always                             | fails if any job above failed. This is the required status check |

Dependabot ([`.github/dependabot.yml`](../.github/dependabot.yml)) opens weekly PRs for Maven, npm and
GitHub Actions updates. Treat them like any other PR: review, wait for green CI, squash and merge.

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
| `npm run lint` | oxlint. Warnings fail CI, so keep it at zero |
| `npm run typecheck` | TypeScript check |
| `npm test` / `npm run test:watch` | Vitest, once / in watch mode |
| `npm run test:coverage` | Tests + coverage report in `frontend/coverage/` |

Tests live next to the code they test: `Something.tsx` -> `Something.test.tsx`.

IDE support: install **SonarQube for IDE** (VS Code / IntelliJ) and connect it to the SonarQube Cloud
project ("connected mode"). You will see the same issues while you type.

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
7. In the `protect-main` ruleset, enable **Require status checks to pass** and add **CI result**.
