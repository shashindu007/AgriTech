import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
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
