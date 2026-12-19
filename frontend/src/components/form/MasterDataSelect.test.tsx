import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import type { ReactNode } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../stores/preferences'
import { CropSelect } from './CropSelect'
import { DistrictSelect } from './DistrictSelect'
import { UnitSelect } from './UnitSelect'

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status })
}

const answers: Record<string, () => Response> = {
  '/api/crops/crops': () =>
    json(200, [
      { id: 4, nameEn: 'Carrot', nameSi: 'කැරට්', active: true },
      { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි', active: true },
    ]),
  '/api/shared/districts': () => json(500, { code: 'INTERNAL_ERROR' }),
  '/api/shared/units': () =>
    json(200, [
      { id: 5, code: 'KG', kind: 'WEIGHT', nameEn: 'Kilogram' },
      { id: 1, code: 'ACRE', kind: 'AREA', nameEn: 'Acre' },
    ]),
}

beforeEach(() => {
  vi.stubGlobal('fetch', async (path: string) => answers[String(path)]())
})

function wrap(children: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}>{children}</QueryClientProvider>)
}

function optionTexts(select: HTMLElement) {
  return within(select)
    .getAllByRole('option')
    .map((option) => option.textContent)
}

describe('shared master list drop-downs', () => {
  it('lists the active crops by name, with the crop id as the value', async () => {
    wrap(<CropSelect label="Crop" />)

    const select = screen.getByLabelText('Crop')
    expect(select).toBeDisabled()
    expect(await screen.findByRole('option', { name: 'Beans' })).toHaveValue('3')
    expect(select).toBeEnabled()
    expect(optionTexts(select)).toEqual(['Choose…', 'Beans', 'Carrot'])
  })

  it('shows Sinhala names when the screen is in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    wrap(<CropSelect label="බෝගය" />)

    expect(await screen.findByRole('option', { name: 'කැරට්' })).toBeInTheDocument()
  })

  it('offers only units of the asked kind', async () => {
    wrap(<UnitSelect label="Unit" kind="WEIGHT" placeholder="No unit" />)

    await screen.findByRole('option', { name: 'Kilogram' })
    expect(optionTexts(screen.getByLabelText('Unit'))).toEqual(['No unit', 'Kilogram'])
  })

  it('says how to recover when the list cannot be loaded', async () => {
    wrap(<DistrictSelect label="District" />)

    expect(
      await screen.findByText('The list could not be loaded. Reload the page.'),
    ).toBeInTheDocument()
  })
})
