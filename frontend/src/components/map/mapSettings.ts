/** A point on the map, in degrees: lat = north–south, lng = east–west. */
export type LatLng = { lat: number; lng: number }

/** The middle of Sri Lanka. Use it when a screen has no point yet. */
export const SRI_LANKA_CENTER: LatLng = { lat: 7.87, lng: 80.77 }

/** A box around Sri Lanka and its islands, the same as on the server (SaveLocation). */
export const SRI_LANKA_BOX = {
  latitude: { min: 5.8, max: 9.95 },
  longitude: { min: 79.4, max: 82 },
} as const

/** Zoom 7 shows the whole island; bigger numbers zoom in (18 = single houses). */
export const SRI_LANKA_ZOOM = 7

/** Map pictures (tiles) from OpenStreetMap. {z} = zoom, {x}/{y} = which square. */
export const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'

/** OpenStreetMap's licence says this credit must always be visible on the map. */
export const OSM_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
