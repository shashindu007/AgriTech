# Screen size check (ATC-099)

Checked on Sun 27 and Mon 28 Dec 2026, on a laptop with made-up data, in the Chromium browser of the
development tool, by changing the window size. ATC-099 is **not finished**: real phones and Safari are
still to do, see the end of this page.

## What was checked

Every page and form below at 360, 390, 768, 1024 and 1440 px, in English and Sinhala.

| Who | Pages | Forms |
|---|---|---|
| Signed out | home, register, sign in, forgot and reset password, terms | sign-up for all four roles |
| Farmer | home, farm, crops, previous crops, reminders, calendar, costs, income, market, listings, offers, orders, prices, weather, profile | farm, plot, crop, stage, farm work, costs, harvest, reminder, income, listing, cancel order, profile |
| Buyer | home, market, listing, my offers, orders, prices, profile | offer, report, cancel order, profile |
| Dealer, officer | home, profile, my application (waiting and approved) | application |
| Administrator | admin home, verifications, reports, master lists, data status, audit history, prices, weather warnings, guidance, announcements | the forms on these pages, and approve, reject, remove badge, hide, warn and suspend |

A new farmer and a new buyer without any records were checked too, for the pages that say "nothing here yet".

For every size we looked for: a page wider than the screen, text that is cut off or wider than its box,
anything to tap under 44 px, and content behind the bottom menu.

**Wed 30 Dec 2026, again**, on the pages of Release 2 and the ones that changed since: costs, income and
printed summary, notifications and their settings, audit history, statistics, price alerts, my shop, my
products and product reviews. 360, 390, 768 and 1440 px, English and Sinhala, for every role, with and
without records, against the real backend in the containers of the browser tests.

## Result

No page is wider than the screen, and the bottom menu does not cover the end of a page.

## Found and fixed

| Problem | Fix |
|---|---|
| Map zoom buttons were 30 px | 44 px (`components/map/MapView.module.css`) |
| "Sign in" link on the home page was 43 px wide | at least 44 px (`app/pages/HomePage.module.css`) |
| In Sinhala, the Admin label was wider than its pill in the bottom menu | a long label gets more room (`components/ui/BottomNav.module.css`) |
| Links under the sign-in, register and password forms, and "My application" on the profile, were 17 px high | 44 px (`AccountPages.module.css`) |
| Links on pages with nothing to show yet were 17 px high | 44 px (`components/ui/EmptyState.module.css`) |
| "Back" links and article titles on the admin guidance pages were 21 px high | 44 px (`AdminGuidance.module.css`) |
| On 30 Dec: in Sinhala, the round end of the green pill in the bottom menu cut the first and last letter, on every phone up to 430 px wide | a less round pill on phones (`components/ui/BottomNav.module.css`) |
| On 30 Dec: at 400 to 429 px, two words of the administrator's bottom menu broke into two lines | the larger menu text starts at 430 px (`--text-menu` in `styles/tokens.css`) |

Left as they are:

- The small "Leaflet" and "OpenStreetMap" links under the map. They are the map's credit text.
- Between 1024 and 1439 px the app name next to the logo is hidden when the menu needs the room.

## Still to do

- A real Android phone and a real iPhone, and Safari.
- The team has to agree on the list of browsers and phones.
