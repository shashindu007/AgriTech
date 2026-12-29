# Map component (`components/map`)

Shared map for every screen that shows a place: plot location (ATC-011), listings, weather.
Owner: Gayash. Built with Leaflet + OpenStreetMap (docs/rules/frontend.md).

## Show a map

```tsx
import { MapView } from '../../components/map/MapView'
import { SRI_LANKA_CENTER, SRI_LANKA_ZOOM } from '../../components/map/mapSettings'
```

```tsx
<MapView label={t('farms:plot.mapLabel')} center={SRI_LANKA_CENTER} zoom={SRI_LANKA_ZOOM} />
```

| Prop              | Needed | What it does                                                             |
| ----------------- | ------ | ------------------------------------------------------------------------ |
| `label`           | yes    | Screen-reader name of the map. Pass translated text from the i18n files. |
| `center`          | yes    | `{ lat, lng }` in the middle of the map.                                 |
| `zoom`            | yes    | 7 = whole island, 12 = a town, 16 = fields, 18 = single houses.          |
| `pin`             | no     | `{ lat, lng }` where the pin goes. No pin when left out.                 |
| `onPick`          | no     | Turns the map into a picker; called with `{ lat, lng }` of the click.    |
| `unavailableText` | no     | What to do when the map cannot be shown, for example type the location.  |
| `className`       | no     | Extra class, for example to change the height (default 320px).           |

On a page that shows the map only sometimes, use `LazyMapView` with the same props. The map code (45 KB) is
then downloaded when the map appears.

## Pick a point (ATC-011)

```tsx
const [point, setPoint] = useState<LatLng>()

<MapView
  label={t('farms:plot.pickLabel')}
  center={point ?? SRI_LANKA_CENTER}
  zoom={point ? 16 : SRI_LANKA_ZOOM}
  pin={point}
  onPick={setPoint}
/>
```

- Mouse and touch: tap the map to pick that point.
- Keyboard: tab to the map, move it with the arrow keys, zoom with `+` / `-`, press Enter to pick the middle.
- Still give a way to type the coordinates in the form, as the story says ("pin or coordinates").

## When the map service does not work (ATC-103)

When not one tile can be loaded, the map says "The map cannot be shown now" with a "Try again" button, and takes no
taps: nobody can see what they choose. One missing tile shows no message. `watchTiles.ts` decides this. Pass
`unavailableText` to say what the user can do instead ([outside-services.md](../../../../docs/outside-services.md)).

## Rules

- **Privacy:** for another user's farm, pass only the rounded point or district the API returns.
  Never send an exact location to the browser and round it there: anyone can read the network data.
- **Credit:** the "© OpenStreetMap contributors" credit is always shown. Do not hide it with CSS.
- **Tiles:** we use the public OpenStreetMap tile server, which is fine for development and a small pilot
  ([tile usage policy](https://operations.osmfoundation.org/policies/tiles/)). Heavy use needs another tile provider.
- **Colours:** the frame and the pin use `tokens.css` only. Change them there, not in a screen.

## Tests

`MapView.test.tsx` checks the label, the credit link, the pin, a click, the Enter key and a map service that
does not work.
jsdom has no real layout, so tests cannot check how the map looks; open it in the browser for that.
