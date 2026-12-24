# Announcements (ATC-095)

Administrators publish official news for everyone, for a role, for districts, or for a role in districts. Code:
backend module `guidance`, frontend `features/guidance`.

| Endpoint | Who |
|----------|-----|
| `GET /api/guidance/announcements` | Everyone who is signed in: what is shown now and meant for them |
| `GET`, `POST /api/admin/announcements`, `PUT /{id}`, `POST /{id}/end` | Administrators |

## Who sees what

- No role means every role. No districts means every district.
- With a role **and** districts both must match: farmers in Kandy, not all farmers and everybody in Kandy.
- The server takes the roles from the access token and the district from the user's profile (`UserDistrictsApi`).
- **Only farmers have a district until ATC-007 and ATC-008 are merged.** Then add the profiles of buyers, dealers
  and officers to `UserDistrictQueries`. Until then they see only announcements without a district.
- A farmer who lives in Kandy and farms in Matale does not see news for Matale. For important news choose everyone.

## When it is shown

Days are calendar days in Sri Lanka: from the first day to the end of the last day.

| State | Meaning |
|-------|---------|
| `PLANNED` | The first day is still to come |
| `SHOWN` | Users see it now |
| `OVER` | The last day is past, or an administrator ended it. It can no longer be changed |

- An announcement is never deleted, so we always know what users saw.
- Correcting and ending need a reason. The reason is in the log `audit.announcements` until the audit service
  (ATC-097) is merged.
- A correction sends the `version` that was opened. When another administrator changed it since then, the answer is
  409 and nothing is saved.
- The text is plain text. Never show it as HTML.

## Different from the ER diagram

Title and text in Sinhala and English, several districts, whole days instead of times, and the role as text. The
diagram needs an update.
