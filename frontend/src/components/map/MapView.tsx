import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useRef } from 'react'
import styles from './MapView.module.css'
import { OSM_ATTRIBUTION, OSM_TILE_URL, type LatLng } from './mapSettings'

type MapViewProps = {
  /** Says what the map shows, for screen readers. Pass translated text, e.g. "Location of Plot A". */
  label: string
  /** The point in the middle of the map */
  center: LatLng
  /** How close: 7 = whole island, 18 = single houses */
  zoom: number
  /**
   * Where to put the pin. For another user's farm, pass only the rounded point the API sends,
   * never an exact location (docs/rules/frontend.md).
   */
  pin?: LatLng
  /**
   * Makes the map a picker: called with the point the user clicks. Keyboard users move the map
   * with the arrow keys and press Enter to pick the middle of the map.
   */
  onPick?: (point: LatLng) => void
  className?: string
}

// The pin is drawn with CSS (MapView.module.css), so it uses the design colours and needs no image.
const pinIcon = L.divIcon({ className: styles.pin, iconSize: [24, 24] })

/** OpenStreetMap map with the credit always visible. Leaflet draws inside the section. */
export function MapView({ label, center, zoom, pin, onPick, className }: Readonly<MapViewProps>) {
  const containerRef = useRef<HTMLElement>(null)
  const mapRef = useRef<L.Map | null>(null)
  const pinLat = pin?.lat
  const pinLng = pin?.lng

  // 1. Create the map once, when the component appears. Remove it when it disappears.
  useEffect(() => {
    if (!containerRef.current) {
      return
    }
    const map = L.map(containerRef.current)
    L.tileLayer(OSM_TILE_URL, { attribution: OSM_ATTRIBUTION, maxZoom: 19 }).addTo(map)
    mapRef.current = map
    return () => {
      map.remove()
      mapRef.current = null
    }
  }, [])

  // 2. Move the map whenever the center or zoom changes.
  useEffect(() => {
    mapRef.current?.setView([center.lat, center.lng], zoom)
  }, [center.lat, center.lng, zoom])

  // 3. Show the pin, and move it when the point changes.
  useEffect(() => {
    const map = mapRef.current
    if (!map || pinLat === undefined || pinLng === undefined) {
      return
    }
    const marker = L.marker([pinLat, pinLng], {
      icon: pinIcon,
      interactive: false,
      keyboard: false,
    }).addTo(map)
    return () => {
      marker.remove()
    }
  }, [pinLat, pinLng])

  // 4. Picker mode: a click picks that point; Enter picks the middle of the map.
  useEffect(() => {
    const map = mapRef.current
    if (!map || !onPick) {
      return
    }
    const handleClick = (event: L.LeafletMouseEvent) => {
      onPick({ lat: event.latlng.lat, lng: event.latlng.lng })
    }
    const handleKey = (event: L.LeafletKeyboardEvent) => {
      if (event.originalEvent.key === 'Enter') {
        const middle = map.getCenter()
        onPick({ lat: middle.lat, lng: middle.lng })
      }
    }
    map.on('click', handleClick)
    map.on('keydown', handleKey)
    return () => {
      map.off('click', handleClick)
      map.off('keydown', handleKey)
    }
  }, [onPick])

  return (
    <section
      ref={containerRef}
      aria-label={label}
      className={[styles.map, className].filter(Boolean).join(' ')}
    />
  )
}
