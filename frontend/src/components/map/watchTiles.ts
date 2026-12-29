import {
  bounds,
  point,
  type Coords,
  type GridLayer,
  type Map as LeafletMap,
  type TileEvent,
} from 'leaflet'

/**
 * Watches the pictures (tiles) of a map (ATC-103) and says when not one of the tiles in view can
 * be shown, and when they are back. One missing tile among others is not worth a message. Tiles
 * next to the view, which Leaflet keeps too, do not count: the user cannot see them.
 *
 * Call it after the layer is on the map, so Leaflet has asked for new tiles before this looks.
 * @returns stops watching
 */
export function watchTiles(
  map: LeafletMap,
  layer: GridLayer,
  onChange: (unavailable: boolean) => void,
) {
  /** The tiles that were answered, and whether each one is a picture or a failure */
  const answered = new Map<HTMLElement, { coords: Coords; loaded: boolean }>()

  const inView = (coords: Coords) => {
    // After a zoom, Leaflet keeps the tiles of the old zoom for a moment
    if (coords.z !== map.getZoom()) return false
    const size = layer.getTileSize()
    const corner = point(coords.x, coords.y).scaleBy(size)
    return map.getPixelBounds().intersects(bounds(corner, corner.add(size)))
  }

  const check = () => {
    if (layer.isLoading()) return
    const visible = [...answered.values()].filter(({ coords }) => inView(coords))
    onChange(visible.length > 0 && !visible.some(({ loaded }) => loaded))
  }

  const handlers = {
    tileload: ({ tile, coords }: TileEvent) => {
      answered.set(tile, { coords, loaded: true })
      if (inView(coords)) onChange(false)
    },
    tileerror: ({ tile, coords }: TileEvent) => {
      answered.set(tile, { coords, loaded: false })
    },
    tileunload: ({ tile }: TileEvent) => {
      answered.delete(tile)
    },
    load: check,
  }
  layer.on(handlers)
  // Moving to tiles that failed before loads nothing new
  map.on('moveend', check)
  return () => {
    layer.off(handlers)
    map.off('moveend', check)
  }
}
