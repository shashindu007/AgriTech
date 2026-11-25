# Error tracking with Sentry

Owner: Gayash. Work Plan v1.2, Sat 24 Oct ("Sentry for server + website").

When the website or the server crashes for a user, Sentry saves the error (which file and
line, which version, which page or endpoint) and emails us. We see bugs before users tell us.

Status: **website and backend done.**

## Where to look

- Sentry organization: `agritech-connect` at sentry.io (data stored in the EU).
- Projects: `agritech-web` (website) and `agritech-api` (backend).
- Ask Gayash for an invite. Every member gets their own login; do not share one.
- Free plan: 5,000 errors a month. Error monitoring only: no Session Replay (it records
  the user's screen), no tracing, no logs (logs go to Loki, metrics to Prometheus).

## How it works in the website

| File | What it does |
|------|--------------|
| `frontend/src/app/sentry.ts` | Starts Sentry, and removes personal data before an error is sent |
| `frontend/src/app/instrument.ts` | Calls `initSentry()`. `main.tsx` imports it on its **first line**, because imports run before any other code: Sentry is then running while the rest of the app loads. Keep it first |
| `frontend/src/main.tsx` | Passes React's errors to Sentry (`onUncaughtError`, `onCaughtError`, `onRecoverableError`) |
| `frontend/src/app/pages/ErrorPage.tsx` | The "Something went wrong" page. React Router shows it when a page crashes, and React passes the error on to Sentry |
| `frontend/vite.config.ts` | Uploads source maps to Sentry during the Cloudflare build |

Sentry is **off** when `VITE_SENTRY_DSN` is empty: on laptops, in CI and in tests.

## Privacy (docs/rules/README.md)

Before an error leaves the browser, `sentry.ts` removes:

- phone numbers (`0771234567`, `94771234567`, `+94 77 123 4567`) -> `[phone]`.
  A bare 9-digit number (`771234567`) is not caught, because that pattern would also hide IDs.
- email addresses -> `[email]`
- exact map points (4 or more decimals, such as `6.927079`) -> `[location]`
- the part of every URL after `?`, the user, cookies, headers and request bodies
- the raw values of `console.log(...)` calls (only the cleaned message is kept)

The tests in `frontend/src/app/sentry.test.ts` prove this. If you add data that could be
personal, add a test for it there. Never call `Sentry.setUser()` with a phone or email.

## Settings

All of them are set in **Cloudflare Pages -> agritech-connect -> Settings -> Variables and
Secrets**, separately for **Production** and **Preview**.

| Name | Type | Value | Secret? |
|------|------|-------|---------|
| `VITE_SENTRY_DSN` | Text | DSN of `agritech-web` (Sentry -> Project settings -> Client Keys) | No. It is in the public website code anyway and only lets someone send errors |
| `VITE_SENTRY_ENVIRONMENT` | Text | `production` or `preview` | No |
| `SENTRY_ORG` | Text | `agritech-connect` | No |
| `SENTRY_AUTH_TOKEN` | **Secret** | Sentry organization token (Settings -> Developer Settings -> Organization Tokens) | **Yes.** Password manager and Cloudflare only |

Names starting with `VITE_` end up in the website, so never put a secret in one.
If the auth token ever leaks (chat, screenshot, commit), revoke it in Sentry at once and
create a new one.

## Source maps and releases

The website code is squeezed into one file (`index-xxxx.js`). A source map translates it
back to our real files, so Sentry shows `PriceRow.tsx:42` instead of `index.js:1:48213`.

- Only the Cloudflare build has `SENTRY_AUTH_TOKEN`. There `@sentry/vite-plugin` makes hidden
  source maps, uploads them to Sentry and keeps them out of `dist`, so the public website
  never serves our source code. Look for `Successfully uploaded source maps to Sentry` in
  the build log.
- The release is the git commit Cloudflare builds (`CF_PAGES_COMMIT_SHA`). Each error shows
  which version it came from.
- Without the token (laptops, CI, tests) the plugin does nothing.

## Try it on your laptop

1. Create `frontend/.env.local` (Git ignores it):

   ```
   VITE_SENTRY_DSN=<DSN of agritech-web>
   VITE_SENTRY_ENVIRONMENT=local
   ```

2. Restart `npm run dev`. Vite reads `.env.local` only when it starts.
3. Open http://localhost:5173 in an **Incognito window**. Some Chrome extensions make Sentry
   switch itself off: the console then says `[Sentry] You cannot use Sentry.init() in a
   browser extension`.
4. In the browser console, run:

   ```js
   setTimeout(() => { throw new Error('Sentry test, call 0771234567') })
   ```

5. In Sentry -> Issues, the error appears within a minute as `... call [phone]`, with
   environment `local`. Resolve it afterwards.
6. Put `#` in front of the DSN line again, so everyday local errors do not use up the free plan.

## How it works in the backend

| File | What it does |
|------|--------------|
| `backend/pom.xml` | `sentry-spring-boot-4-starter` and `sentry-logback` (version in `sentry.version`) |
| `backend/src/main/resources/application.properties` | Sentry settings, all under `sentry.` |
| `backend/.../shared/config/SentryConfig.java` | Removes personal data before an error is sent. Same rules as the website |
| `infra/docker/compose.staging.yaml`, `compose.prod.yaml` | Pass `SENTRY_DSN`, the environment and the release to the backend |

Our `GlobalExceptionHandler` turns every unexpected error into a friendly 500, so Sentry
never sees the error itself. It does see the log: every `log.error(...)` line becomes a
Sentry issue (`sentry-logback`). This also covers background jobs and event listeners.
Lower log lines (`info`, `warn`) are attached to the issue as breadcrumbs, the steps
before the error.

So: **log real problems with `log.error(...)` and pass the exception** as the last
argument (`log.error("Price import failed", ex)`), so Sentry gets the stack trace.
Expected problems (bad input, not found, conflict) are `ApiException`s and never reach Sentry.

Sentry is **off** when `SENTRY_DSN` is empty: on laptops, in CI and in tests.
Error monitoring only, like the website: no tracing, no Sentry logs.

### Privacy

`send-default-pii=false`: no user, IP address, cookies, headers or request bodies.
On top of that, `SentryConfig` removes phone numbers, emails, exact map points and
query strings from messages, exceptions and breadcrumbs, and drops the raw values of a
log line (`log.error("SMS to {} failed", phone)` is sent as `SMS to [phone] failed`).
The tests in `SentryConfigTests` prove this. Never put personal data in a tag or in
`Sentry.setUser()`.

### Settings (server `.env`)

| Name | Value | Secret? |
|------|-------|---------|
| `SENTRY_DSN` | DSN of `agritech-api` (Sentry -> Project settings -> Client Keys) | Keep it in the server `.env` only. It only lets someone send errors, but it is not public like the website's |

`SENTRY_ENVIRONMENT` (`staging` or `production`) and `SENTRY_RELEASE` (the deployed image
tag, `BACKEND_TAG`) are set in the compose files. No source maps are needed: Java stack
traces already show our real files and lines.

### Try it on your laptop

1. In `infra/docker/.env`, set `SENTRY_DSN=<DSN of agritech-api>`.
2. Start the backend (`./mvnw spring-boot:run` in `backend/`). Environment is `local`.
3. Make any endpoint throw an unexpected error (for example a temporary
   `throw new IllegalStateException("Sentry test, call 0771234567")` in a controller), and call it.
4. In Sentry -> Issues the error appears as `... call [phone]`. Resolve it, remove the test
   code, and empty `SENTRY_DSN` again.

## When an error comes in

1. Open it in Sentry -> Issues. Check the environment (`production`, `preview`, `local`)
   and the release (commit).
2. Assign it to yourself, or post it in the team chat with the link. Do not paste
   screenshots that show user data.
3. Fix it in a `fix/ATC-<id>-...` branch, then click **Resolve** in Sentry.
