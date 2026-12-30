# Accounts, sessions and roles

Owner: Winuka. Stories ATC-001 to ATC-009.

## Sign-in

| What | Where it lives | How long |
|------|----------------|----------|
| Access token (JWT with user ID and roles) | Browser memory only | 15 minutes |
| Refresh token | HttpOnly cookie `agritech_refresh`, sent only to `/api/accounts/auth` | 14 days without use, 90 days at most |
| Hash of the refresh token | Table `sessions` | Until it expires |

- Each refresh replaces the refresh token. When a used token comes back later than 10 seconds
  after that, it was copied: every session of that user ends.
- Sign-in attempts are limited per account and place (5, then one more every 3 minutes) and per
  account (30, then one more every 2 minutes). The counts are in Valkey.
- The times are in `application.properties` (`agritech.accounts.session.*`).

## Forgotten password

1. "Forgot your password?" on the sign-in page sends `POST /api/accounts/password-reset/request`
   with the email. The answer is always 202, so nobody can find out who has an account.
2. An active account gets an email in its language (Tamil in English for now) with a link to
   `/reset-password#token=...`. The code is after `#`, so the browser never sends it to a server,
   not even in a `Referer` header. The page removes it from the address at once.
3. The page sends the code and the new password to `POST /api/accounts/password-reset/confirm`.

| Rule | Value |
|------|-------|
| A link works | once, for 30 minutes |
| Links per account | 3 an hour; more requests get the same 202 but no email |
| Stored | only the SHA-256 hash of the code (table `verification_codes`) |
| A new password | follows the sign-up rules, ends every session and every other link |

### Emails

`EmailSender` in `shared.mail` sends in the background, so a request never waits for the email
server. A job that has to know whether it worked calls `sendAndWait`, as the emails about news do
([notifications.md](notifications.md#emails)). It asks `AccountsApi.findEmailRecipient` for the
address and language, and gets nothing for an account that is not active.

Settings come from `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`,
`MAIL_STARTTLS`, `MAIL_FROM` and `WEBSITE_URL` (the start of every link).

- **On a laptop**, `docker compose -f infra/docker/compose.local.yaml up -d` starts Mailpit too.
  With the values of `.env.example`, every email shows at http://localhost:8025 and none reaches a
  real mailbox.
- **Without `MAIL_HOST`** no email leaves the app; the log says so. Tests always run this way.
- **On a server**, set the email server from the password manager and `WEBSITE_URL` to the public
  address, in the server `.env`. `compose.staging.yaml` and `compose.prod.yaml` pass all seven
  settings to the backend and do not start without `MAIL_HOST` and `WEBSITE_URL`. The email server
  is not part of `/health`.

## Sign-up

| Who | Endpoint | Role | Own details |
|-----|----------|------|-------------|
| Farmer | `POST /api/accounts/register` | FARMER at once | `farmer_profiles` |
| Buyer or trader | `POST /api/accounts/register/buyer` | BUYER at once | `buyer_profiles` |
| Agro-dealer | `POST /api/accounts/register/dealer` | DEALER after approval | `dealer_profiles` |
| Agricultural officer | `POST /api/accounts/register/officer` | OFFICER after approval | `officer_profiles` |

A farmer sees and changes the details with `/api/accounts/farmer-profile` (ATC-004): district,
village, phone, the year they started farming and a few words about the farm. Only the district is
needed. The answer holds the profile only, never the account (email, password, status, roles); that
is `/api/accounts/me`. The phone and the village are private.

A buyer sees and changes the details with `/api/accounts/buyer-profile`. Phone numbers are saved as
`+94` and 9 digits, however they were typed.

## Language

`users.preferred_language` (SI, EN or TA) is the user's language (ATC-005). Sign-up saves the
language of the page; `PUT /api/accounts/me/language` changes it, and the sign-in answer and `/me`
return it. Emails use it too. The website has no Tamil text yet, so a Tamil user sees English with a
label, and the choice of Tamil stays saved.

## What others see (privacy controls)

Everything is private until the user shares it (ATC-006). On the profile page each user chooses
whether the people they trade with see their name, phone, email and, for farmers, village
(`GET/PUT /api/accounts/me/privacy`). The page shows exactly what they see now. The table is
`privacy_settings`; no row means nothing is shared.

Another module that shows the other side of a trade, for example an order, asks:

```java
SharedContact contact = accountsApi.findSharedContact(otherUserId); // null fields are hidden
```

- Call it only for someone who really trades with this user: the module checks that first.
- A blocked account shares nothing. Never read the contact details any other way.
- The exact place of a plot has its own switch (`plots.share_exact_location`, ATC-011).

## Verification

Farmers and buyers have their role from the sign-up and can use the market without being verified;
the verification only adds a badge (`Role.isBadgeOnly()`). They ask with
`POST /api/accounts/farmer-profile/verification-request` or
`POST /api/accounts/buyer-profile/verification-request`. The table `verification_requests` keeps every
request; the newest one of a user and role is the state now, and only `APPROVED` counts as verified.

`ProfileVerificationService` has the rules for both:

- Asking needs a saved phone number (400), because an administrator contacts it.
- A new name or phone number (for a buyer also the business name) makes an approved request `REMOVED`
  and an open request new, because an administrator checked the old one. The district, the village and
  the rest change nothing.
- The name belongs to the account, so a new name takes both badges, whichever profile or
  application it was changed on.
- A dealer or officer who was approved cannot change the name on a farmer or buyer profile (409).

A listing shows whether the seller is verified (`sellerVerified`, ATC-060) and an offer whether the
buyer is (`buyerVerified`). A badge says who the person is; it promises nothing about the produce.

### Dealers and officers

A dealer or officer has **no role** until an administrator approves the account, so the normal role
checks lock every tool. After signing in they see "My application" with the state, the reason of a
refusal, and a form to correct the details and add up to 3 photos of documents
(`/api/accounts/application`).

- Each change makes a new request, so an administrator never approves details they did not see.
- When an administrator takes the role away, the state becomes `REMOVED` and the user can ask again.

### Administrators decide (ATC-090, ATC-091)

The page `/admin/verifications` shows who waits and who is verified. Its endpoints are in the admin
module (`/api/admin/verifications`) and use `AccountsApi`:

```java
accountsApi.findOpenVerifications(List.of("DEALER", "OFFICER"), 20, 0);
accountsApi.approveVerification(requestId, adminId);
accountsApi.rejectVerification(requestId, adminId, reason); // the user sees the reason
accountsApi.removeVerification(requestId, adminId, reason); // takes an approved badge back
accountsApi.findVerified(userIds, "BUYER"); // who gets a badge on a screen
accountsApi.findApprovedDealer(userId); // the business farmers may see, empty when suspended or not approved
accountsApi.findApprovedDealers(userIds); // the same for many dealers at once, by user ID
```

- An administrator opens a document with `GET /api/shared/files/{id}`.
- A farmer or buyer without a phone number cannot be approved (409).
- Nobody can decide their own request (409); another administrator has to.
- Removing a dealer or officer also takes the role and ends the sessions. A farmer or
  buyer keeps both.
- A decision publishes `VerificationDecided`, a removal `VerificationRemoved`, in the same transaction.
- The rules that users read are in the `verificationRules` texts (`common.json`).

## Roles

A new endpoint needs two things, or `EndpointPermissionTests` fails:

1. `@PreAuthorize` on the method or the class. Use `isAuthenticated()` for every signed-in user.
2. A line in `EndpointPermissionTests.RULES` when no line covers it yet.

A new page goes inside the right `RequireRole` in `frontend/src/app/router.tsx`. The menus and the
role lists are in `frontend/src/app/navigation.ts`. Hiding a page is only for the user's comfort;
the server always decides.

An administrator changes roles with `PUT /api/admin/users/{id}/roles`:

```json
{ "roles": ["FARMER", "OFFICER"] }
```

The list replaces the old roles and the user has to sign in again. An access token that was already
given keeps the old roles for up to 15 minutes; only a suspended account is refused at once (see
`moderation.md`). The last administrator cannot be removed.

## The first administrator

A new database has no administrator, and there is no built-in password on purpose. Once per
environment:

1. Create a normal account on the website, with a strong password.
2. Run this in the database of that environment, with the email address of that account:

   ```sql
   INSERT INTO agritech.user_roles (user_id, role_id)
   SELECT u.id, r.id
   FROM agritech.users u, agritech.roles r
   WHERE lower(u.email) = lower('name@example.com') AND r.code = 'ADMIN';
   ```

   It must say `INSERT 0 1`.
3. Sign out and in again.

This administrator gives all other roles through the API.
