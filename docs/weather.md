# Weather forecast (ATC-032)

Farmers see a 7-day forecast for one of their plots, a place on the map or the main town of a district. Data comes from
[Open-Meteo](https://open-meteo.com/en/docs). Code: backend module `weather`, frontend `features/weather`.

| Address | Who | Place |
|---------|-----|-------|
| `GET /api/weather/forecast?districtId=4` | farmers, administrators | main town of the district |
| `GET /api/weather/forecast/plots/{plotId}` | farmers, own plots only (else 404) | see "Places" |
| `POST /api/weather/forecast/map-point` | farmers, administrators | the point in the body |

## How a forecast is found

1. **Valkey** has a copy that is still fresh: use it.
2. The **database** (`weather_forecasts`) has one younger than 3 hours: use it, and copy it to Valkey.
3. Ask **Open-Meteo**, save the answer in the database, copy it to Valkey.
4. Open-Meteo fails: send the last saved forecast with `stale: true`. The page marks it as old.
   Nothing saved: `503 SERVICE_UNAVAILABLE`.

A value Open-Meteo does not give is stored and sent as empty (`null`), never as 0. The page says "Not available".

## What is in Valkey

| Key | What it does | Kept for |
|-----|--------------|----------|
| `weather:v1:forecast:<gridKey>` | Fast copy of a fresh forecast | Until the forecast is 3 hours old |
| `weather:v1:refreshing:<gridKey>` | Someone is asking Open-Meteo now, so others get the saved forecast and do not ask too. With nothing saved yet, they ask as well | At most 30 seconds |
| `weather:v1:paused:<gridKey>` | The last call failed: do not ask again yet | 1 minute |

The database is the source of truth. If Valkey is down, the page still works, only slower.
Change `v1` in `ForecastCache` when the saved shape (`Forecast`, `ForecastDay`) changes.

## Places

Which place stands for a plot (ATC-031, `FarmsApi.findPlotPlaces`):

1. Its own place on the map.
2. Else the place of another plot in use on the same farm, the one added first. A farmer with many small plots
   needs only one pin.
3. Else the main town of the district (`DistrictTown`, one point per district, GeoNames).

`place` in the answer says which one it was, and the page tells the farmer. The size of a plot does not matter.

- `grid_key` is the point rounded to **0.01 degrees (about 1 km)**. Places in one square share one saved forecast
  and one Open-Meteo call. It is only a **name** for the saved row.
- The Architecture document and the ER diagram say 0.1 degrees (11 km). That is too large for the hills: on 29 Dec
  2026 four points in one such square near Nuwara Eliya had highest temperatures from 17.7 to 20.5 °C. Update both
  documents. Inside 1 km a steep hill can still make a small difference.
- **Limit:** a square in use needs at most 8 calls a day (one every 3 hours). About 1,000 squares fit in the free
  10,000 calls. More need the paid plan.
- **Never ask Open-Meteo for the rounded point.** On 20 Dec 2026 the rounded point of Nuwara Eliya was 190 m
  higher than the town, and its highest temperature was 15.1 °C instead of 19.0 °C.

### A place is private

- A plot or a map point is rounded to 3 decimals (about 100 m, `WeatherPoint.near`) **before** it goes to
  Open-Meteo or into `weather_forecasts`. The exact place stays in the plot. The answer has no coordinates.
- A map point is sent with POST and is not in the page address, because logs and browsers keep addresses. It is
  not saved for the user.
- A user can ask for 30 map points an hour (then 429), so nobody uses up our Open-Meteo calls. Without Valkey
  nothing is counted.
- A map point has no known district, so the page asks the user to choose one for the official warnings. We never
  guess it.

## Dates and times

- Days are calendar days in Sri Lanka.
- `fetched_at` is when we got the forecast. `issued_at` (when the source made it) stays empty, because
  Open-Meteo does not send it. Never show one as the other.

## Official warnings (ATC-035)

The Department of Meteorology has no interface for programs, so an administrator copies each warning from the
official text at `/admin/weather`. Never write or translate the meaning of a warning yourself.

| Endpoint | Who |
|----------|-----|
| `GET /api/weather/warnings?districtId=4` | Farmers and administrators: warnings that count now |
| `GET`, `POST /api/admin/weather/warnings`, `PUT /{id}`, `POST /{id}/end` | Administrators |

- Shown from `issued_at` until just before `valid_until`, in the chosen districts only. Not cached.
- A warning is never deleted. A wrong one is corrected and a cancelled one is ended, both with a reason. The
  reason is in the audit history ([audit.md](audit.md)).
- A correction sends the `version` that was opened. When another administrator changed the warning since then,
  the answer is 409 and nothing is saved, so their change is not lost.
- The page asks every 5 minutes, also without internet. Then it says that the warnings could not be loaded,
  instead of keeping an old "no warnings".
- Ending a warning sets `valid_until` to that moment. The end it had before is only in the audit history.
- The only source is `DEPT_OF_METEOROLOGY` (database check). A new source needs a migration.
- An empty list means that no warning was entered. It does not mean the weather is safe, so never say so.
- Title and message are in Sinhala and English. The ER diagram has one column for each: it needs an update.

## Is the weather refreshed? (ATC-094)

`GET /api/admin/weather/status` (administrators) shows the last successful update of every district, on the page
`/admin/data-status`. It reads only what is saved and never asks Open-Meteo.

| State | Meaning |
|-------|---------|
| `OK` | Refreshed as planned |
| `LATE` | Crops grow there, and the forecast is older than 6 hours. About 4 hours is normal: 3 hours of reuse and an hourly job |
| `NO_DATA` | Crops grow there, but no forecast is saved |
| `NOT_IN_USE` | No crop grows there, so nothing refreshes it. No problem |

- A district has one line, also with many places. It shows the worst place, the oldest update and how many places
  have growing crops. It never shows where they are.
- The page does not know why a forecast is late. The reason is in the server log.
- The job `weather-alerts` refreshes the forecasts. With `JOBS_ENABLED=false`, or when every alert rule is off,
  districts become `LATE`.

## Terms of Open-Meteo

Read on 20 Dec 2026: [terms](https://open-meteo.com/en/terms), [licence](https://open-meteo.com/en/licence).

- The free service is for **non-commercial use**, with fewer than 10,000 calls a day. Sites with
  subscriptions or advertising are commercial. The terms do not say how a marketplace without them counts:
  **ask info@open-meteo.com before the public launch.**
- The data is CC BY 4.0. The credit link must stay next to the forecast.
- For a paid plan set `OPEN_METEO_URL=https://customer-api.open-meteo.com` and `OPEN_METEO_API_KEY` in the
  server's `.env`. No code change is needed. The key travels in the request URL, so a failed call is
  logged only as the HTTP status or the kind of error (`OpenMeteoClient`), never with the URL or the answer.

## Weather alerts (ATC-034)

Every hour the job `weather-alerts` compares the forecast with every active crop and saves the **risks**.
A forecast is reused for 3 hours, so most runs ask Open-Meteo nothing.

- `GET /api/weather/alerts` (farmers): my alerts from today on. Crops with the same day, risk and place
  (square of about 1 km) are one entry, so five small beds side by side give one alert.
- `POST /api/weather/alerts/dismiss`: hides an entry for good.

### Rules

The rules are rows in `weather_alert_rules`. A value **from the threshold on** is a risk.

| Condition | Threshold | On? |
|-----------|-----------|-----|
| `HEAVY_RAIN` | 50 mm in a day | Yes |
| `HIGH_TEMP` | 35 °C | No: normal in Anuradhapura, very unusual in Nuwara Eliya. Needs numbers per crop |
| `STRONG_WIND` | 50 km/h | No |

**An agriculture officer has not confirmed these numbers yet.** We chose 50 mm because past Open-Meteo
forecasts (6 towns, December 2025 to November 2026) reached it on 1 to 7 days a year in each town, and
100 mm on 2 days in all six together.

To change a rule, write a new migration. No Java change is needed:

```sql
update weather_alert_rules set threshold_value = 60, updated_at = now() where condition = 'HEAVY_RAIN';
```

`crop_id` and `crop_stage` make a rule for one crop or stage. Empty means all.

### How a check works

- Only today and the next 2 days: a forecast further ahead changes too often.
- The risk is gone from a new forecast: the alert is withdrawn. It comes back if the risk does.
- The forecast is old (`stale`) or not there, or the value is missing: the alerts stay as they are.
- The place is the one of the plot (see "Places"). The job asks once per square, and the alert names the place.
- One square fails: the others are still saved. The job then counts as failed and runs again.
- Five squares in a row without a new forecast: Open-Meteo is probably down, so the job stops until the next run.
  Each run uses another order, so every square gets its turn.
- After a farmer moves the pin of a plot, its alerts can be one hour behind.

### Text

Always "risk", never a certainty, and never "safe" when there is no alert. The card shows the value, the place,
the source and the time of the forecast, and says that it is not an official warning. We give no farming advice
in an alert; the card links to the guidance.

### Messages in the bell (ATC-038)

After each check the same job tells the farmers about new risks (`AlertNotificationService`).

- One message per **farm, risk and day**, however many crops or plots it is about. It names the farm, the first crop
  and how many other kinds of crops: "Risk of heavy rain: Fri 1 Jan", "Hill Farm · Beans and 2 more crops".
- The key is `weather:{farmId}:{condition}:{date}`, so nobody is told twice, also when the forecast goes 51, 49, 51 mm.
  Another crop with the same risk later gives no new message; the weather page shows it.
- No message for a hidden alert, a finished crop or a removed plot, and none when a risk goes away: farmers could
  read that as "the weather is safe".
- The alerts are saved first, and each message has its own transaction. One that fails deletes nothing. The job then
  counts as failed, and the next run sends it.
- It opens `/weather?plotId=7&alert=HEAVY_RAIN:2027-01-01`. When that alert is not in the list any more, the page says
  so, but not why: the forecast may have changed, or the farmer hid it or finished the crop.
- The message never has a place, a district or coordinates.
- A farmer can switch these messages off in the notification settings (ATC-086). The weather page still shows the
  alerts. After switching on again, the next run tells about the risks that are still there.

Only in the app: a farmer who does not open it sees nothing. Official warnings are not in the bell yet.

### Switching jobs on

`JOBS_ENABLED=true`. It is on in Docker (local, staging, production). For `./mvnw spring-boot:run` set it in
`infra/docker/.env`. JobRunr's tables come from our migration, because the application user may not create tables.
**When you update JobRunr**, check if its new version has new SQL files, and add them in a new migration.

## Weather beside a task (ATC-037)

Every open reminder with a plot shows the forecast of its day (`TaskWeather`), for the place of the
plot. The reminder sends `plotId`; the page then asks for the forecast of that plot, once per plot
(ATC-031), and names the place that was used.

- The day is the calendar day in Sri Lanka. For a late task it is today, because the work would be done now.
- The forecast is for the whole day, not for the hour of the task, and the text says so.
- More than 2 days ahead it also says that the forecast can still change. More than 6 days ahead there is none
  yet, and nothing is asked.
- Never say that a day is safe or good for the work. Show the values: the farmer decides.
- Without a forecast the task still works. No plot, or a removed plot: no weather.
- `crops` may not use `weather` (a cycle), so `app/router.tsx` puts the two together.

## Tests

Tests never call the real service: the test settings point to an address where nothing listens.
