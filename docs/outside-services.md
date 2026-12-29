# When an outside service is down (ATC-103)

The app uses services that we do not control. When one of them stops, three things must stay true:

1. The user reads a clear message: what does not work, and what they can do.
2. The last data we have stays on the screen, with its time, and is marked as old.
3. Farm records are never lost. Saving a record does not wait for an outside service.

## Each service

| Service | When it does not work, the user sees | What stays safe |
|---|---|---|
| Open-Meteo (weather) | The last saved forecast, marked "This is an old forecast" with its update time. Without one: "The weather service is not available now" | Everything. The server asks again after 1 minute ([weather.md](weather.md)) |
| OpenStreetMap (map) | "The map cannot be shown now", with "Try again". The coordinates can be typed, and the location is optional | The plot is saved with or without a location. A tap on the empty map saves nothing |
| Cloudflare R2 (photos) | "Photos cannot be sent now" at an upload. "The photo cannot be shown now" in place of a picture | What was typed in the form. The server saves no record of a photo that was not stored ([uploads.md](uploads.md)) |
| Email | Nothing on the screen: the email is sent in the background after the change is saved | The change itself. Emails about news are tried again for up to 3 hours ([notifications.md](notifications.md#emails)). For the others the failure is in the server log, and **the email is not sent again** |
| Valkey | Nothing. Weather pages can be slower | Everything. Sign-in attempts are counted on each server until it is back |
| Our own server | An error with "Try again" when nothing was loaded yet, or the old-data notice below | Open forms, with everything typed in them |

"Forgot password" never says that an email failed. The answer is the same for every address, so nobody can find out who
has an account. Its text says to ask for a new link when nothing comes.

Reference prices are read from our own database. An import that fails keeps the prices that are there, each with its
report date.

## Old data on the website

TanStack Query keeps what it loaded when a reload fails. A page keeps showing it and adds the notice:

```tsx
import { OldDataNotice } from '../../../components/status/OldDataNotice'

<OldDataNotice queries={[farms, plots]} />
```

- The notice shows nothing while everything is up to date, so a page always includes it.
- It says when the data was loaded and has a "Try again" button for the queries that failed.
- Show the full error only when there is **no data**: check `!query.data`, not `query.isError`. A page that checks
  `isError` takes an open form away, with everything typed in it.
- After a 401 or 403 old data is never shown. Use `isNoAccess(query.error)` from `lib/queryProblems.ts`.

The website keeps old data only while it is open. After a full reload there is nothing to show. When the phone itself
has no internet, most reloads wait and run by themselves when it is back; the notice does not appear for that.

## Try it

1. Open the page, then the developer tools of the browser.
2. **Map:** "Network" > "Block request URL" > `tile.openstreetmap.org`, then open the plot form.
3. **Photos:** block the address of a photo and open the listing.
4. **Old data:** open "My farm" and start a plot. Stop the server, wait 30 seconds, go to another browser tab and come
   back. The notice appears and your text stays in the form.
5. **Weather:** start the server without internet and choose a district.

Automatic tests: `OldDataNotice.test.tsx`, `MapView.test.tsx`, `Photo.test.tsx`, `FileUpload.test.tsx`, one test on
each page that keeps old data, and `FileServiceTests`, `ForecastApiTests` and the email tests on the server.
