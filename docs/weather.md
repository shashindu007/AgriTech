# Weather forecast (ATC-032)

Farmers see a 7-day forecast for the main town of a district. Data comes from
[Open-Meteo](https://open-meteo.com/en/docs). Code: backend module `weather`, frontend `features/weather`.

`GET /api/weather/forecast?districtId=4` (farmers and administrators)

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

- `DistrictTown` has one point per district (GeoNames). Plot locations come with ATC-011 and ATC-031.
- `grid_key` is the point rounded to 0.1 degrees. It is only a **name** for the saved row.
- **Never ask Open-Meteo for the rounded point.** On 20 Dec 2026 the rounded point of Nuwara Eliya was 190 m
  higher than the town, and its highest temperature was 15.1 °C instead of 19.0 °C.
- **For ATC-031:** all places in one grid square share one saved forecast. In the hills two plots in one square
  can be at very different heights, so decide there how to handle height before plots use the same key.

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
  reason is in the log `audit.weather` until the audit service (ATC-097) exists.
- A correction sends the `version` that was opened. When another administrator changed the warning since then,
  the answer is 409 and nothing is saved, so their change is not lost.
- The page asks every 5 minutes, also without internet. Then it says that the warnings could not be loaded,
  instead of keeping an old "no warnings".
- Ending a warning sets `valid_until` to that moment. The end it had before is only in the audit line.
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

- `GET /api/weather/alerts` (farmers): my alerts from today on. Crops with the same day, risk and district
  are one entry.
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
- One district fails: the others are still saved. The job then counts as failed and runs again.
- The place is the main town of the district, until ATC-031.

### Text

Always "risk", never a certainty, and never "safe" when there is no alert. The card shows the value, the place,
the source and the time of the forecast, and says that it is not an official warning. We give no farming advice
in an alert; the card links to the guidance.

### Switching jobs on

`JOBS_ENABLED=true`. It is on in Docker (local, staging, production). For `./mvnw spring-boot:run` set it in
`infra/docker/.env`. JobRunr's tables come from our migration, because the application user may not create tables.
**When you update JobRunr**, check if its new version has new SQL files, and add them in a new migration.

## Weather beside a task (ATC-037)

Every open reminder with a plot shows the forecast of its day (`TaskWeather`), for the main town of the plot's
district. The reminder sends `districtId`; the page then asks `GET /api/weather/forecast`, once per district.

- The day is the calendar day in Sri Lanka. For a late task it is today, because the work would be done now.
- The forecast is for the whole day, not for the hour of the task, and the text says so.
- More than 2 days ahead it also says that the forecast can still change. More than 6 days ahead there is none
  yet, and nothing is asked.
- Never say that a day is safe or good for the work. Show the values: the farmer decides.
- Without a forecast the task still works. No plot, or a removed plot: no weather.
- `crops` may not use `weather` (a cycle), so `app/router.tsx` puts the two together.

## Tests

Tests never call the real service: the test settings point to an address where nothing listens.
