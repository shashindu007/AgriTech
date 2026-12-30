# API rules

The website talks to the server only through `/api`. In production a Cloudflare Pages Function forwards
`/api` to the server, so the website and API share one address (needed for the HttpOnly refresh cookie).
In development, Vite forwards `/api` to `localhost:8080`.

## URLs
- Pattern: `/api/<module>/<things>`, with the module name first and plural nouns after it.
  - `GET /api/farms/plots` – list my plots
  - `GET /api/farms/plots/12` – one plot
  - `POST /api/marketplace/listings` – create a listing
  - `POST /api/marketplace/offers/17/accept` – an action that is not plain create/update/delete
- Lowercase, words joined with `-` (for example `/api/prices/market-prices`).
- IDs in the path are the `bigint` IDs from the database.
- Admin screens use `/api/admin/...`. Only `POST /api/admin/reports` is for every signed-in user (ATC-062).

## Methods and status codes

| Method | Use | Success |
|--------|-----|---------|
| `GET` | Read | `200` |
| `POST` | Create, or an action such as `/accept` | `201` with the new record, or `200` for an action |
| `PUT` / `PATCH` | Change a record | `200` |
| `DELETE` | Remove or archive | `204` |

Errors: `400` invalid input, `401` not signed in, `403` signed in but not allowed, `404` not found
(also used when the record belongs to someone else, so IDs are not leaked), `409` conflict
(for example, not enough quantity left), `429` too many attempts.

## Requests and responses
- Request records: `<Action><Thing>Request`, for example `CreatePlotRequest`.
- Response records: `<Thing>Response`, for example `PlotResponse`. Never return an entity.
- JSON field names in `camelCase`. Dates and times in ISO-8601. Reminders use Sri Lanka time.
- Every request body is validated (Jakarta Validation). Error messages are simple and say how to fix the problem.
- Every module returns the same error format, defined once in `shared/error`.
- Responses never contain private data the caller may not see (phone, email, exact farm location).

## Error format
Every error, from every module, has the same JSON shape (RFC 9457 "problem details",
content type `application/problem+json`). It is built in `shared/error`.

```json
{
  "status": 400,
  "title": "Invalid input",
  "detail": "Please fix the marked fields.",
  "code": "VALIDATION_FAILED",
  "errors": [
    { "field": "quantity", "message": "Enter a quantity above 0." }
  ]
}
```

- `code` says what went wrong. The website uses it to pick the message in the user's language.
  Codes are listed in `shared/error/ErrorCode.java` and never change once used:
  `VALIDATION_FAILED`, `BAD_REQUEST`, `UNAUTHORIZED`, `FORBIDDEN`, `ACCOUNT_SUSPENDED`, `NOT_FOUND`, `METHOD_NOT_ALLOWED`,
  `CONFLICT`, `CROP_FINISHED`, `PLOT_REMOVED`, `FILE_TOO_LARGE`, `FILE_TYPE_NOT_ALLOWED`,
  `FILE_UNREADABLE`, `OFFER_EXISTS`, `OFFER_CHANGED`, `OFFER_CLOSED`, `ORDER_CHANGED`, `OWN_LISTING`,
  `REPORT_EXISTS`, `TOO_MANY_REQUESTS`, `SERVICE_UNAVAILABLE`, `INTERNAL_ERROR`.
- `errors` is only there for `VALIDATION_FAILED`: one entry per field that failed a check.
- `detail` is a short English message for the user. Write it in simple words and say how to fix the problem.
- A `500` never shows what happened inside the server. The details go only to the server log.

In a service, throw instead of building the answer yourself:

| Situation | Throw | Status |
|-----------|-------|--------|
| Not found, or it belongs to someone else | `new NotFoundException("Plot")` | 404 |
| Breaks a business rule now (not enough quantity, offer expired) | `new ConflictException("Only 100 kg is left. Lower the quantity.")` | 409 |
| An outside service is down and there is no saved data to show | `new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "message")` | 503 |
| Any other case with its own code | `new ApiException(ErrorCode.X, "message")` | from the code |

For input checks, put Jakarta Validation annotations with a clear message on the request record,
for example `@Positive(message = "Enter a quantity above 0.") int quantity`, and add `@Valid` in the controller.
The 401 and 403 answers come from Spring Security, not from a controller. When the security setup is
added, its handlers must build the same format with `ApiProblem.of(ErrorCode.UNAUTHORIZED, ...)` and
`ApiProblem.of(ErrorCode.FORBIDDEN, ...)`.

## OpenAPI and generated types (ADR-006)
- The OpenAPI description is generated from the code by springdoc 3.x.
- Frontend TypeScript types are generated from it into `frontend/src/api/generated/`.
  Never write or edit these types by hand. The build generates them again, so they are not committed.
- Give every endpoint a short summary of its own and the right tag (the module name), so the docs stay
  readable. `OpenApiDocsTests` checks this.
- The error format, and which endpoints need a sign-in, are added for you in
  `shared/config/OpenApiConfig.java`. The second comes from `@PreAuthorize`.
- Changing an API, its generated types and the screen that uses it happens in the same pull request.
