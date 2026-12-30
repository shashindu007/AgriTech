# Farming guidance

Farmers read guidance and local advice from approved sources. Administrators and agricultural officers
write it (ATC-041, ATC-042). Code: backend module `guidance`, frontend `features/guidance`.

## Who may do what

| Step | Officer | Administrator |
|------|---------|---------------|
| Write a draft, tag a crop and districts | yes | yes |
| Change a draft, send it for review | only their own | all |
| Change it while it is in review | no | yes |
| Publish, send back with a reason | no | yes |
| Correct, translate, archive | no | yes |

An account gets the OFFICER role only after an administrator approved it, so every officer here is verified.
Farmers see only `PUBLISHED` articles.

## Steps

`DRAFT` → `IN_REVIEW` → `PUBLISHED` → `ARCHIVED`. "Send back" makes it a `DRAFT` again, with the reason.
The source is needed before a draft is sent for review.

The officer who wrote it gets a notification when it is published or sent back, and can switch this off in
`/notifications/settings`. Administrators get none: new advice is in Manage guidance, under "In review".

## Endpoints

| Endpoint | Who |
|----------|-----|
| `GET /api/guidance/articles`, `/{id}`, `/filter-options` | Farmers, officers, administrators: published only |
| `GET`, `POST /api/guidance/articles/mine`, `GET`, `PUT /{id}`, `POST /{id}/submit`, `GET /form-options` | Officers |
| `/api/admin/guidance/articles/…` | Administrators |

For an officer, an article of somebody else is 404, and changing or submitting one that is not a draft is
409. When an administrator added another language, the officer can change only the text, because all languages
share their tags. `OfficerGuidanceService` checks only this. The rules of an article are in `GuidanceReviewService`, for both.

On the website, both sides use the same components. `GuidanceDesk` (`admin` or `mine`) chooses the endpoint.
