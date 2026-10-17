# How we work

Short version of Development Work Plan v1.2, section 8. Read it before your first pull request.

## Team rules
The full rules for code, APIs, naming and UI design are in [docs/rules/](docs/rules/README.md).
Every pull request follows them.

## Daily routine (2.5 hours)
| Time        | Do this |
|-------------|---------|
| 0:00 - 0:15 | `git checkout main && git pull`. Review one teammate PR. On ops duty: check alerts and last night's backup. |
| 0:15 - 0:25 | Read today's task in the plan. Give the AI the story, acceptance criteria and related files. Ask for a plan first. |
| 0:25 - 2:00 | Build in small steps. Run and understand every part. |
| 2:00 - 2:20 | Run tests. Check the screen at phone size. |
| 2:20 - 2:30 | Commit, push, open/update the PR, move the card, write one line on where you stopped. |

## Branches
- `main` is protected: no direct pushes. Every change goes through a pull request.
- One branch per story: `feature/ATC-047-reference-prices`
- Other branches: `fix/ATC-061-double-accept`, `chore/ci-pipeline`, `docs/runbook`

## Commits
`ATC-047: add price list API` - story ID first, then what changed, in the present tense.
Small commits, pushed at least once a day.

## Pull requests
- Fill in the PR template. Keep PRs small (one story or one task).
- Needs **one approval** from another member and a **green CI build** before merge.
- Use "Squash and merge". Delete the branch after merging.
- Reviewer checks: acceptance criteria, server-side permission check, tests, i18n keys, no secrets.

## Backend rules
- Code goes into its module (`backend/src/main/java/lk/agritech/connect/<module>`); see `docs/architecture/module-map.md`.
- Other modules may only use a module's root package (public API) and its `events` package. Never import from another module's `internal`.
- `ModularityTests` enforces this. If you need a new dependency between modules, agree it with the team and update `allowedDependencies` in `package-info.java` in the same PR.
- Database changes only as new Flyway files: `V<yyyyMMddHHmm>__<module>_<what>.sql`. Never edit a migration that is already on `main`.

## Frontend rules
- Feature code lives in `frontend/src/features/<module>`, shared UI in `frontend/src/components`.
- No hard-coded visible text: add keys to `en` and `si`, and the same key to `ta`.

## Code quality
CI builds, tests and runs SonarQube on every PR; the SonarQube quality gate must pass.
Before pushing, run `./mvnw spring-javaformat:apply` and `./mvnw verify` (backend), and
`npm run lint`, `npm run typecheck` and `npm test` (frontend). Details: [docs/ci-and-code-quality.md](docs/ci-and-code-quality.md).

## Secrets
Never put passwords, API keys or real user data in code, commits, chat, screenshots or AI tools.
Use the team password manager, GitHub environment secrets and the server `.env` file.
