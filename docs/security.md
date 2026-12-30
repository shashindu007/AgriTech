# Security

Owner: Winuka. Story ATC-100. The list follows [OWASP ASVS](https://owasp.org/www-project-application-security-verification-standard/)
level 1 and NFR-SEC-01 to 10 of the SRS. Go through it again before each release.

## When you add an endpoint

| Test (`backend/src/test/.../shared/security`) | Fails when | What you do |
|------|------------|-------------|
| `EndpointPermissionTests` | an endpoint has no `@PreAuthorize`, or a role may call too much | add it, and a line in `RULES` |
| `NoLoginTests` | an endpoint answers someone without a token | nothing, it covers new endpoints by itself |
| `WrongUserTests` | someone reaches a record of another user, or an endpoint with an ID is in no table | add a line in `OWNED` with a right request, or in `NOBODYS` with the reason |
| `InputValidationTests` | a request is not `@Valid`, or a text has no longest length | add `@Valid` or `@Size` |

A record of someone else is always **404**, the same as one that does not exist, so nobody can find out
which IDs are used.

## Limits

Too many requests get a **429** `TOO_MANY_REQUESTS` with the seconds to wait in `Retry-After`. The counts are in
Valkey, without any address or email in them (only a hash). When Valkey is down, the server counts by itself.

| What | Counted per | Limit |
|------|-------------|-------|
| Every request with a token | user | 300 a minute |
| Sign-in | account and place | 5, then 1 every 3 minutes |
| Sign-in | account, from everywhere | 30 an hour |
| Sign-in | place, all accounts | 30 a minute |
| New accounts | place | 60 an hour |
| Asking for or using a password link | place | 30 an hour |
| Password links | account | 3 an hour |
| New access tokens (refresh) | place | 300 a minute |
| Other requests without a token | place | 300 a minute |
| Uploads | user | 100 a day |

- A **place** is an internet address. Many phones of one mobile network share one address, and so does a
  village office where a group registers. That is why these numbers are far above what one person needs. Raise them for a
  day before a big registration event: `AGRITECH_LIMITS_REGISTER_REQUESTS=300` in the server's `.env` and Compose file.
- The numbers are in `application.properties` (`agritech.limits.*`), the code is in `shared/limit`.
- The address comes from `X-Client-Ip`, written by our Cloudflare function and by nginx. Someone who finds the
  address of the server can call it directly and write their own, so a limit per place slows a program down but is
  no proof of anything. The limits per account and per user do not depend on it.

## Browser headers

| Where | File |
|-------|------|
| Website on Cloudflare Pages | `frontend/public/_headers` |
| Website in our container | `frontend/nginx.conf` (the same; a test compares them) |
| API | `SecurityConfig` |

The Content-Security-Policy of the website lets the browser load only our own scripts, styles and fonts, pictures
from OpenStreetMap and our photo storage, and send errors to Sentry. **When a page needs a new outside address, add it to both
files**, or the browser blocks it. Look in the browser's console for "Content Security Policy".

## Checklist

Checked on 29 December 2026.

| | What | How we know |
|-|------|-------------|
| ✅ | Nothing private without a token | `NoLoginTests` calls every endpoint |
| ✅ | Each role only its own tools | `EndpointPermissionTests` |
| ✅ | Nobody reaches records of someone else, also not with an ID inside a request | `WrongUserTests` |
| ✅ | Access token for 15 minutes, in the memory of the page only; refresh token in an HttpOnly, Secure, SameSite=Strict cookie, used once | `SignInApiTests`, `SecurityTests` |
| ✅ | A suspended user is out at once | `SignInApiTests`, `ModerationApiTests` |
| ✅ | Passwords: BCrypt, at least 8 characters, never in a log | `PasswordConfigTests`, `RegisterApiTests` |
| ✅ | Sign-in and password reset do not tell who has an account | `SignInApiTests`, `PasswordResetApiTests` |
| ⚠️ | Registration does tell it (409 for a used email address) | Accepted: the person must know what to do. The limit stops trying many |
| ✅ | Limits on requests | `RequestLimitFilterTests`, `RateLimiterTests`, `SignInLimiterTests` |
| ✅ | Every input is checked on the server | `InputValidationTests`, the API tests of each module |
| ✅ | No SQL from text of a user: only named parameters | Code review, SonarQube |
| ✅ | Errors never show details of the server | `ErrorHandlingTests` |
| ✅ | Uploads: type by content, 5 MB, saved again without the place, private links | [uploads.md](uploads.md) |
| ✅ | Safety headers on the website and the API | `SecurityTests`, `safetyHeaders.test.ts` |
| ✅ | Names, phones, emails and places are not in logs or Sentry | `PersonalDataTests`, `JsonLogsTests`, `sentry.test.ts` |
| ✅ | Metrics only on the private port 9091; API description off in production | `SecurityTests`, `compose.prod.yaml` |
| ✅ | No secrets in the repository; no known critical holes in libraries and images | CI: gitleaks, Trivy, Dependabot |
| ⬜ | HTTPS only, tested on [securityheaders.com](https://securityheaders.com) | Needs the public address |
| ⬜ | Server: firewall 80/443/SSH, SSH keys only, `.env` with 600, fail2ban | Needs the server. The commands are ready ([runbook](runbook/server-setup.md#3-make-the-server-safe)) |
| ⬜ | The server answers only our Cloudflare function, so nobody can choose their own `X-Client-Ip` | Needs the server |
| ⬜ | Test by someone outside the team | After the pilot |

## Found and fixed in this review

- A null character in the audit search was a server error (500). Now every one that no field check catches is a 400.
- Eight texts and one list had no longest length.
- The website signed the user out when a refresh was answered with anything below 500. A 429 now keeps them signed in.
- There was no limit on registration, password reset, refresh and normal requests.
- The website and the API had no Content-Security-Policy, HTTPS-only and Permissions-Policy headers.
- The API description was open in production too.
- The server accepted a request of any size. Caddy now stops everything above 8 MB.
