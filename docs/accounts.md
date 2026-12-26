# Accounts, sessions and roles

Owner: Winuka. Stories ATC-001, ATC-002, ATC-007, ATC-008 and ATC-009.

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

## Sign-up

| Who | Endpoint | Role | Own details |
|-----|----------|------|-------------|
| Farmer | `POST /api/accounts/register` | FARMER at once | `farmer_profiles` |
| Buyer or trader | `POST /api/accounts/register/buyer` | BUYER at once | `buyer_profiles` |
| Agro-dealer | `POST /api/accounts/register/dealer` | DEALER after approval | `dealer_profiles` |
| Agricultural officer | `POST /api/accounts/register/officer` | OFFICER after approval | `officer_profiles` |

A buyer sees and changes the details with `/api/accounts/buyer-profile`. Phone numbers are saved as
`+94` and 9 digits, however they were typed.

## Verification

A buyer can use the market without being verified. `POST
/api/accounts/buyer-profile/verification-request` asks for it. The table `verification_requests`
keeps every request; the newest one of a user and role is the state now, and only `APPROVED` counts
as verified. A verified buyer who changes the name or the business name becomes `REMOVED` and asks
again, because an administrator checked the old name.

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
```

- An administrator opens a document with `GET /api/shared/files/{id}`.
- Nobody can decide their own request (409); another administrator has to.
- Removing a dealer or officer also takes the role and ends the sessions. A buyer keeps the role.
- A decision publishes `VerificationDecided`, a removal `VerificationRemoved`, in the same transaction.
- The rules that users read are in the `verificationRules` texts (`common.json`).
- Farmers cannot ask to be verified yet, so a listing always shows "Not verified".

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
given keeps the old roles for up to 15 minutes. The last administrator cannot be removed.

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
