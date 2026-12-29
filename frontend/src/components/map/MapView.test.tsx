import { fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MapView } from './MapView'
import { SRI_LANKA_CENTER, SRI_LANKA_ZOOM } from './mapSettings'

describe('MapView', () => {
  it('has a label for screen readers and always shows the OpenStreetMap credit', () => {
    render(<MapView label="Location of Plot A" center={SRI_LANKA_CENTER} zoom={SRI_LANKA_ZOOM} />)

    expect(screen.getByRole('region', { name: 'Location of Plot A' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'OpenStreetMap' })).toHaveAttribute(
      'href',
      'https://www.openstreetmap.org/copyright',
    )
  })

  it('shows a pin only when a point is given', () => {
    const { container, rerender } = render(
      <MapView label="Plot map" center={SRI_LANKA_CENTER} zoom={SRI_LANKA_ZOOM} />,
    )
    expect(container.querySelector('.leaflet-marker-icon')).toBeNull()

    rerender(
      <MapView
        label="Plot map"
        center={SRI_LANKA_CENTER}
        zoom={SRI_LANKA_ZOOM}
        pin={{ lat: 7.29, lng: 80.63 }}
      />,
    )
    expect(container.querySelectorAll('.leaflet-marker-icon')).toHaveLength(1)
  })

  it('sends the clicked point to onPick', () => {
    const onPick = vi.fn()
    render(
      <MapView label="Pick plot" center={{ lat: 7.29, lng: 80.63 }} zoom={12} onPick={onPick} />,
    )

    // jsdom has no real layout (the map is 0 x 0 px), so a click lands near the middle point
    // (pixel rounding moves it a few metres).
    fireEvent.click(screen.getByRole('region', { name: 'Pick plot' }), { clientX: 0, clientY: 0 })

    expect(onPick).toHaveBeenCalledTimes(1)
    const point = onPick.mock.calls[0][0] as { lat: number; lng: number }
    expect(point.lat).toBeCloseTo(7.29, 3)
    expect(point.lng).toBeCloseTo(80.63, 3)
  })

  it('picks the middle of the map when Enter is pressed (keyboard users)', () => {
    const onPick = vi.fn()
    render(
      <MapView label="Pick plot" center={{ lat: 7.29, lng: 80.63 }} zoom={12} onPick={onPick} />,
    )

    fireEvent.keyDown(screen.getByRole('region', { name: 'Pick plot' }), { key: 'Enter' })

    expect(onPick).toHaveBeenCalledTimes(1)
    const point = onPick.mock.calls[0][0] as { lat: number; lng: number }
    expect(point.lat).toBeCloseTo(7.29, 5)
    expect(point.lng).toBeCloseTo(80.63, 5)
  })

  it('does not pick anything when no onPick is given', () => {
    render(<MapView label="View only" center={SRI_LANKA_CENTER} zoom={SRI_LANKA_ZOOM} />)

    // Nothing to assert on a callback; this only checks that a key press does not crash the map.
    expect(() =>
      fireEvent.keyDown(screen.getByRole('region', { name: 'View only' }), { key: 'Enter' }),
    ).not.toThrow()
  })
})

describe('MapView when the map service does not work (ATC-103)', () => {
  // jsdom gives the map no size. With one, Leaflet asks for several tiles.
  beforeEach(() => {
    vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(600)
    vi.spyOn(HTMLElement.prototype, 'clientHeight', 'get').mockReturnValue(600)
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  const title = 'The map cannot be shown now'

  function renderMap() {
    const onPick = vi.fn()
    const { container } = render(
      <MapView
        label="Pick plot"
        center={{ lat: 7.29, lng: 80.63 }}
        zoom={12}
        onPick={onPick}
        unavailableText="Type the place below."
      />,
    )
    const tiles = () => [...container.querySelectorAll('img.leaflet-tile')]
    const map = screen.getByRole('region', { name: 'Pick plot' })
    expect(tiles().length).toBeGreaterThan(1)
    return { onPick, tiles, map }
  }

  it('says so and takes no taps, because nobody can see what they choose', () => {
    const { onPick, tiles, map } = renderMap()

    tiles().forEach((tile) => fireEvent.error(tile))

    expect(screen.getByRole('status')).toHaveTextContent(title)
    expect(screen.getByRole('status')).toHaveTextContent('Type the place below.')
    fireEvent.click(map, { clientX: 0, clientY: 0 })
    fireEvent.keyDown(map, { key: 'Enter' })
    expect(onPick).not.toHaveBeenCalled()
  })

  it('works again after "Try again"', () => {
    const { onPick, tiles, map } = renderMap()
    tiles().forEach((tile) => fireEvent.error(tile))

    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    // The message stays until the map is really back
    expect(screen.getByText(title)).toBeInTheDocument()
    tiles().forEach((tile) => fireEvent.load(tile))

    expect(screen.queryByText(title)).not.toBeInTheDocument()
    fireEvent.keyDown(map, { key: 'Enter' })
    expect(onPick).toHaveBeenCalledTimes(1)
  })

  it('says so when the user moves to a place where nothing loads', async () => {
    const { tiles, map } = renderMap()
    const first = tiles()
    first.forEach((tile) => fireEvent.load(tile))
    const added = () => tiles().filter((tile) => !first.includes(tile))

    fireEvent.focus(map)
    // One screen (600 px) and one tile (256 px) to the right, 80 px at a time. Leaflet moves there in small steps.
    for (let press = 0; press < 11; press++) {
      fireEvent.keyDown(map, { key: 'ArrowRight', keyCode: 39 })
      await new Promise((done) => setTimeout(done, 300))
      added().forEach((tile) => fireEvent.error(tile))
    }

    expect(added().length).toBeGreaterThan(0)
    // Leaflet still keeps tiles that loaded, but nobody can see them
    expect(tiles().some((tile) => first.includes(tile))).toBe(true)
    expect(screen.getByText(title)).toBeInTheDocument()
  })

  it('does not say so while it jumps to another place', () => {
    const texts: (string | null)[] = []
    const view = (zoom: number) => (
      <MapView label="Pick plot" center={{ lat: 7.29, lng: 80.63 }} zoom={zoom} />
    )
    const { container, rerender } = render(view(7))
    const [missing, ...others] = container.querySelectorAll('img.leaflet-tile')
    others.forEach((tile) => fireEvent.load(tile))
    fireEvent.error(missing)
    const observer = new MutationObserver(() => texts.push(container.textContent))

    observer.observe(container, { childList: true, subtree: true })
    rerender(view(16))

    expect(screen.queryByText(title)).not.toBeInTheDocument()
    expect(texts.join()).not.toContain(title)
    observer.disconnect()
  })

  it('says nothing when only one tile is missing', () => {
    const { onPick, tiles, map } = renderMap()
    const [missing, ...others] = tiles()

    others.forEach((tile) => fireEvent.load(tile))
    fireEvent.error(missing)

    expect(screen.queryByText(title)).not.toBeInTheDocument()
    fireEvent.keyDown(map, { key: 'Enter' })
    expect(onPick).toHaveBeenCalledTimes(1)
  })
})
