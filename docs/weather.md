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

## Terms of Open-Meteo

Read on 20 Dec 2026: [terms](https://open-meteo.com/en/terms), [licence](https://open-meteo.com/en/licence).

- The free service is for **non-commercial use**, with fewer than 10,000 calls a day. Sites with
  subscriptions or advertising are commercial. The terms do not say how a marketplace without them counts:
  **ask info@open-meteo.com before the public launch.**
- The data is CC BY 4.0. The credit link must stay next to the forecast.
- For a paid plan set `OPEN_METEO_URL=https://customer-api.open-meteo.com` and `OPEN_METEO_API_KEY` in the
  server's `.env`. No code change is needed. The key travels in the request URL, so a failed call is
  logged only as the HTTP status or the kind of error (`OpenMeteoClient`), never with the URL or the answer.

## Tests

Tests never call the real service: the test settings point to an address where nothing listens.
