# Screen size check (ATC-099)

First round, Sun 27 Dec 2026. Run on a laptop with made-up data, in the Chromium browser of the development
tool, by changing the window size. ATC-099 is **not finished**: see "Still to do".

## What was checked

- Farmer pages: home, farm, crops, previous crops, reminders, calendar, costs, income, market, my listings,
  listing, offers, orders, one order, terms, prices, weather, guidance, profile, notifications, announcements.
- Buyer pages: home, market, listing, my offers, orders, one order, profile.
- Signed out: home, register, sign in, forgot password.
- Farmer forms: farm, plot, crop, farm work, costs, harvest, reminder, income, listing, cancel order, profile.

## Results

| Width | Farmer pages | Farmer forms | Buyer pages |
|---|---|---|---|
| 360 px | English and Sinhala | English and Sinhala | English and Sinhala |
| 390 px | English and Sinhala | not checked | not checked |
| 768 px | English and Sinhala | not checked | not checked |
| 1024 px | English and Sinhala | not checked | not checked |
| 1440 px | English and Sinhala | not checked | not checked |

No page was wider than the screen, and the bottom menu did not cover the end of a page.
Signed out pages were checked at 360 px in English only.

## Found and fixed

| Problem | Fix |
|---|---|
| Map zoom buttons were 30 px | 44 px (`components/map/MapView.module.css`) |
| "Sign in" link on the home page was 43 px wide | at least 44 px (`app/pages/HomePage.module.css`) |

The small "Leaflet" and "OpenStreetMap" links under the map are left as they are. They are the map's credit
text.

## Still to do

- A real Android phone and iPhone, and Safari.
- Dealer, officer and administrator pages.
- Forms at tablet and PC widths, and the buyer's offer form.
- Kalshan's screens after they are on `main`.
