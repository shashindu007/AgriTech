import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it, vi } from 'vitest'
import { LazyMapView } from './LazyMapView'
import { SRI_LANKA_CENTER, SRI_LANKA_ZOOM } from './mapSettings'

const code = vi.hoisted(() => ({ missing: true }))
vi.mock('./MapView', () => ({
  get MapView() {
    return ({ label }: { label: string }) => <section aria-label={label} />
  },
  // import() waits for this one, so it can fail like a lost connection
  get then() {
    if (code.missing) throw new TypeError('Failed to fetch dynamically imported module')
    return undefined
  },
}))

it('says so when the map cannot be downloaded, and can try again', async () => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LazyMapView
        label="Map"
        center={SRI_LANKA_CENTER}
        zoom={SRI_LANKA_ZOOM}
        unavailableText="Type the place."
      />
    </QueryClientProvider>,
  )
  expect(await screen.findByText('Type the place.')).toBeInTheDocument()

  code.missing = false
  await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

  expect(await screen.findByRole('region', { name: 'Map' })).toBeInTheDocument()
})
