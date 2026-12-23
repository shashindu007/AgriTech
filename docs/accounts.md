# Accounts, sessions and roles

Owner: Winuka. Stories ATC-001, ATC-002 and ATC-009.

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
