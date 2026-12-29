# Team rules

Rules for Winuka, Kalshan and Gayash. Every pull request follows them.

| File | What it covers |
|------|----------------|
| [backend.md](backend.md) | Modules, layers, events, database, security, backend tests |
| [api.md](api.md) | REST URLs, requests and responses, errors, OpenAPI and generated types |
| [naming.md](naming.md) | One table with every naming rule (Java, database, URLs, React, i18n, Git) |
| [frontend.md](frontend.md) | Folders, data, forms, languages, maps, frontend tests |
| [ui-design.md](ui-design.md) | Design system "Paddy Green, Rounded": colours, shapes, type, components |

Branches, commits, pull requests and the daily routine are in [CONTRIBUTING.md](../../CONTRIBUTING.md).

## Sources of truth

| Topic | Document |
|-------|----------|
| Table and column names | ER Diagram (15 Oct 2026), 66 tables |
| Stories and acceptance criteria | Product Backlog & User Stories v1.1 |
| Modules, flows, security, hosting | Architecture Design v2.0 and File Structure v2.0 |
| Who does what, and when | Development Work Plan v1.2 |
| Colours, shadows and sizes | `frontend/src/styles/tokens.css` |

If the code and these documents disagree, raise it with the team first. Do not quietly change either one.

## Rules for everyone

### Honest data
- Never invent farm values: fertilizer or pesticide amounts, prices or weather. Use real approved sources,
  or placeholders that are clearly marked as placeholders.
- A price is a "reference price, not an offer". Never call it "live" or "real-time".
- A weather alert describes "a risk, not a certainty".
- Profit, area and harvest comparisons are labelled as estimates.
- Weather and prices always show their source and the update or report date. Old data is labelled as old.

### Security and privacy
- Check permissions on the server for every endpoint. Hiding a button is not enough.
- Validate all input. Never build SQL from strings. Hash passwords with BCrypt.
- Phone, email and exact farm location are hidden by default. Listings show the district and a rounded point only.
- Secrets live only in GitHub environment secrets and the server `.env` file. Never in code, the website, Git,
  chat or screenshots. Share logins only through the team password manager.
- Never put real user data or private farm locations in code, test data or issues.

### Libraries
- Use only the agreed stack (Architecture Design v2.0, section 12). Ask the team before adding a library,
  and check its licence.

### Work style
- Small pull requests, one story or one task each. No large unrelated rewrites.
- Write tests from the story's acceptance criteria.
- The owner of a shared service (login, roles, file upload, notifications, audit, master lists, map component,
  deploy scripts, monitoring) writes a short usage note in the repo.

## Definition of Done
- [ ] All acceptance criteria pass.
- [ ] Backend and UI are finished and connected. The screen follows [ui-design.md](ui-design.md).
- [ ] Permissions are checked on the server.
- [ ] Unit tests are written and pass. The CI build is green, and the change works on staging after merge.
- [ ] Checked at phone and desktop size. All text is in the `si` and `en` files, and the key exists in `ta`.
- [ ] Estimates, sources and dates are labelled where the story shows weather, price or money.
- [ ] Important changes are written to the audit history where the story asks for it.
- [ ] API documentation is updated. Database changes are new Flyway files.
- [ ] The pull request is reviewed and merged, and the card is moved to Done.

## Open decisions

The current code (merged before these rules) differs from the design documents in these places.
The rules follow the design documents unless the last column says otherwise. The team must agree on each
row, then fix the code or this file in one pull request.

Rows 1 to 4 were decided by the whole team on 18 Oct 2026. The code and `module-map.md` were changed in
the same pull request.

| # | Topic | Design documents | Current code | Rule for now |
|---|-------|------------------|--------------|--------------|
| 1 | Backend module names | `accounts`, `farms`, `crops`, `prices`, `inputshop`, `notifications` | Was `identity`, `farm`, `crop`, `pricing`, `inputs`, `notification` | **Decided: design documents.** Packages renamed |
| 2 | `finance` module | None: `farm_income` belongs to `crops` | Separate `finance` module | **Decided: current code.** `finance` owns `farm_income`. If `crops` listened to `OrderCompleted`, `crops` and `marketplace` would depend on each other (a cycle) |
| 3 | Where events live | `shared/events` | `<module>/events` | **Decided: current code.** Each module keeps the events it sends in its own `events` package (needed for row 2) |
| 4 | URL style | `/api/farms/plots/12` | `module-map.md` said `/api/v1/plots` | **Decided: design documents.** `/api/<module>/<things>`, no version |
| 5 | Table names | Exactly as in the ER diagram (`produce_listings`) | `module-map.md` says module prefix (`mkt_offer`) | ER diagram |
| 6 | ID type | `bigint` identity | `module-map.md` mentions `UUID plotId` | ER diagram |
| 7 | Migration file names | `V2026_10_16_0900__<module>_<what>.sql` | `V202610161000__shared_event_publication.sql` | **Current code.** Flyway reads `_` in a version as a dot, so `2026.10.16.0900` would sort before the existing `202610161000` and break the order |
| 8 | Commit messages | Work Plan: `ATC-047: add price list API`. File Structure: `feat(marketplace): accept offer (ATC-066)` | `chore: ...` | Work Plan (same as CONTRIBUTING.md) |
| 9 | Shared UI components | File Structure: `src/shared/components` | `src/components/ui` | **Current code** (also used by the design system) |
| 10 | Frontend feature folders | `auth`, `profile`, `farms`, `crops`, `calendar`, `prices`, ... | Was `identity`, `farm`, `crop`, `pricing`, ... | **Current code.** One folder per backend module, same name (`accounts`, `farms`, `crops`, `finance`, ...) |
| 11 | Tailwind | File Structure lists `tailwind.config.ts` | Not installed | Not used. Styles use `tokens.css` variables only |
| 12 | Final quantity of an order | ER diagram has no column for it | `orders.final_quantity` and `orders.final_quantity_by` (ATC-071) | **Current code**, the team still has to confirm it. The quantity that one side enters must be kept until the other side confirms |
| 13 | Unit of a price alert | ER diagram has no column for it | `price_alerts.unit_id` (ATC-052) | **Current code**, the team still has to confirm it. Without a unit, a target for a kilogram could be compared with the price of a piece |
