# Reports and moderation

Owner: Kalshan. Stories ATC-062 (send a report), ATC-092 (handle reports) and ATC-093 (moderate
listings).

Every signed-in user can report a listing or its seller (`POST /api/admin/reports`). Administrators
handle the reports on the page **Reports** (`/admin/reports`).

## How it works

- All open reports about the same listing or user are one **case**. One decision answers the case.
- The decision is sent for the newest report the administrator saw. A report that came later stays
  open.
- A seller can be reported from several listings. The case then shows all of them, and each report says
  which one it is about. `HIDE_LISTING`, `REMOVE_LISTING` and `ALREADY_HANDLED` need the `listingId`
  then, and close only the reports about that listing. The other reports stay open.
- Every decision needs a reason and makes one row in `moderation_actions`. The closed reports point
  to it with `reports.action_id`. Only `ALREADY_HANDLED` makes no new row: its reports point to the
  decision that hid or removed the listing.
- Nobody decides about themselves (409). An administrator cannot be suspended; take the role away
  first.

| Decision | What happens | Who hears it |
|----------|--------------|--------------|
| `DISMISS` | Nothing changes | Only the reporters |
| `WARN` | The warning counts for the next time | The user, with the reason |
| `HIDE_LISTING` | The listing becomes `HIDDEN`: buyers do not see it, the farmer cannot publish it and nobody can accept its offers | The farmer, with the reason |
| `REMOVE_LISTING` | The listing becomes `REMOVED` for good, see below | The farmer, with the reason, and the buyers with an open offer |
| `ALREADY_HANDLED` | Only for a listing that is hidden or removed: its reports are closed | Only the reporters |
| `SUSPEND_USER` | See below | The user, by email, with the reason |

The reporter only hears that the report was reviewed. The reported user never hears who sent it.

An administrator can take back a hiding and a suspension: `POST /api/admin/moderation/listings/{id}/show-again` and
`POST /api/admin/moderation/users/{id}/lift-suspension`. Listings come back **paused**, so the farmer
decides when they are for sale.

## Photos

The reports and the page **Listings** show the photos of a listing (ATC-055), because a false photo is a
likely reason to take it down. The answer has only `photoIds`; the website asks
`GET /api/shared/files/{id}` for each link, which administrators may open. A tap enlarges a photo.

## Removing a listing

- It is final: nobody can show the listing again. Active, paused, sold out and hidden listings can be
  removed; a draft was never public, and a closed listing is over.
- Open offers end (`OfferEnded`), and the buyers get a notification.
- What is not sold goes back to the harvest, as when the farmer closes the listing.
- Orders stay. When one is cancelled later, its quantity goes back to the harvest too.

## Listings without a report

The page **Listings** (`/admin/listings`) shows the listings of all farmers by status, with a search by
crop or variety (`GET /api/admin/moderation/listings`). Drafts are never shown. An administrator can
hide or remove a listing there with a reason (`POST /api/admin/moderation/listings/{id}/hide` and
`/remove`), but not their own (409).

Open reports about that listing stay in the queue, so the people who sent them still get an answer.
Close them there with **Already handled**.

## A suspended account

- All sessions end, and an access token that is still valid is refused with the next request
  (`BlockedAccountValidator`, one lookup by primary key per request).
- Signing in with the right password answers 403 `ACCOUNT_SUSPENDED`. With a wrong password the answer
  is the same as always, so nobody can find out who has an account.
- Active listings are paused. Open offers on them end (`OfferEnded`) and the user's own offers are
  taken back (`OfferWithdrawn`). Orders stay: the other side can still cancel.

## Which module does what

The admin module decides and writes `moderation_actions`. It calls `AccountModerationApi` (accounts)
and `ListingModerationApi` (marketplace). These interfaces **do not check who is asking**. Accounts
publishes `UserSuspended` inside the transaction, and `SuspendedTraderListener` in the marketplace
stops the trading, so all of it is saved together or not at all.

Still to come with ATC-084: the listings of dealers in the input shop.
