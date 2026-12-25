import { QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createQueryClient } from '../../../app/queryClient'
import { usePreferencesStore } from '../../../stores/preferences'
import type { PreviousCrop } from '../api/queries'
import { PreviousCropsPage } from '../pages/PreviousCropsPage'

// Made-up crops and plots only (docs/rules/README.md)
const beans: PreviousCrop = {
  id: 21,
  plotId: 9,
  plotName: 'North Field',
  cropId: 3,
  crop: { nameEn: 'Test beans', nameSi: 'පරීක්ෂණ බෝංචි' },
  plantingDate: '2020-12-01',
  expectedHarvestDate: '2021-03-01',
  currentStage: 'COMPLETED',
  status: 'COMPLETED',
  // Already the next day in Sri Lanka
  finishedAt: '2021-03-04T20:00:00Z',
  plotRemoved: false,
}
const carrot: PreviousCrop = {
  ...beans,
  id: 22,
  cropId: 4,
  crop: { nameEn: 'Test carrot' },
  plantingDate: '2020-05-01',
}
/** It was still growing when its plot was removed */
const oldBeans: PreviousCrop = {
  ...beans,
  id: 23,
  plotName: 'Old Field',
  plantingDate: '2019-06-01',
  currentStage: 'GROWING',
  status: 'ABANDONED',
  finishedAt: undefined,
  plotRemoved: true,
}

let crops: PreviousCrop[]
let status: number
let records: unknown[]
let asked: string[]

const json = (code: number, body: unknown) => new Response(JSON.stringify(body), { status: code })

beforeEach(() => {
  crops = [beans, carrot, oldBeans]
  status = 200
  records = []
  asked = []
  vi.stubGlobal('fetch', async (path: string) => {
    const address = String(path)
    asked.push(address)
    if (address === '/api/crops/crop-cycles/history') return json(status, crops)
    if (/^\/api\/crops\/crop-cycles\/\d+\//.test(address)) return json(200, records)
    return json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  act(() => usePreferencesStore.setState({ language: 'en' }))
})

function renderPage(query = '') {
  const router = createMemoryRouter(
    [{ path: '/farm/crops/history', element: <PreviousCropsPage /> }],
    { initialEntries: [`/farm/crops/history${query}`] },
  )
  const client = createQueryClient()
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { router, client }
}

/** The part with the crops planted in this year. */
const year = async (name: string) =>
  within(await screen.findByRole('region', { name: `Planted in ${name}` }))

describe('Previous crops page (ATC-025)', () => {
  it('groups the crops by planting year, the latest first', async () => {
    renderPage()

    const in2020 = await year('2020')
    expect(
      screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent),
    ).toEqual(['Planted in 2020', 'Planted in 2019'])
    expect(
      in2020.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent),
    ).toEqual(['Test beans', 'Test carrot'])
    expect(screen.getByRole('link', { name: 'Back to my crops' })).toHaveAttribute(
      'href',
      '/farm/crops',
    )
  })

  it('shows when a crop was finished, as the day in Sri Lanka, and opens its timeline there', async () => {
    crops = [beans]
    renderPage()

    const card = await year('2020')
    expect(card.getByText('Completed')).toBeInTheDocument()
    expect(card.getByText('Finished on')).toBeInTheDocument()
    expect(card.getByText('Fri 5 Mar 2021')).toBeInTheDocument()
    expect(card.getByRole('link', { name: 'Timeline' })).toHaveAttribute(
      'href',
      '/farm/calendar?crop=21&month=2020-12',
    )
    expect(card.queryByRole('button', { name: 'Change plan' })).not.toBeInTheDocument()
  })

  it('shows a crop of a removed plot as stopped, without the calendar', async () => {
    renderPage()

    const card = await year('2019')
    expect(card.getByText('Old Field (plot removed)')).toBeInTheDocument()
    expect(card.getByText('Stopped')).toBeInTheDocument()
    expect(card.queryByText('Finished on')).not.toBeInTheDocument()
    expect(card.queryByRole('link', { name: 'Timeline' })).not.toBeInTheDocument()
  })

  it.each([
    [
      'Stage dates',
      { stage: 'GROWING', changedAt: '2020-12-10T05:00:00Z' },
      'Growing',
      'New stage',
    ],
    [
      'Farm work',
      { id: 1, activityType: 'WEEDING', activityDate: '2020-12-10' },
      'Weeding',
      'Work done',
    ],
    [
      'Costs',
      { id: 2, category: 'LABOUR', expenseDate: '2020-12-10', amountLkr: 900 },
      'Rs 900',
      'Cost type',
    ],
    [
      'Harvest',
      { id: 3, harvestDate: '2021-03-01', quantity: 450, unit: { nameEn: 'Kilogram' } },
      '450 Kilogram',
      'Quantity harvested',
    ],
  ])('keeps the records, without a form: %s', async (button, record, text, field) => {
    crops = [oldBeans]
    records = [record]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: button }))

    expect(await screen.findByRole('listitem')).toHaveTextContent(text)
    expect(screen.queryByLabelText(field)).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('listitem')).not.toBeInTheDocument()
  })

  it.each([
    ['Farm work', 'No work was saved for this crop.'],
    ['Costs', 'No costs were saved for this crop.'],
    ['Harvest', 'No harvest was saved for this crop.'],
  ])('does not ask to add records: %s', async (button, text) => {
    crops = [beans]
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: button }))

    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('shows one crop when chosen, and keeps the choice in the address', async () => {
    const { router } = renderPage()
    const choice = await screen.findByLabelText('Crop')
    // Two plantings of beans are one choice
    expect(within(choice).getAllByRole('option')).toHaveLength(3)
    await userEvent.selectOptions(choice, 'Test beans')

    expect(screen.queryByRole('heading', { name: 'Test carrot' })).not.toBeInTheDocument()
    expect(screen.getAllByRole('heading', { name: 'Test beans' })).toHaveLength(2)
    expect(router.state.location.search).toBe('?crop=3')

    await userEvent.selectOptions(choice, 'All crops')
    expect(screen.getByRole('heading', { name: 'Test carrot' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('')
  })

  it.each(['?crop=99', '?crop=abc'])('shows all crops for a wrong address (%s)', async (query) => {
    renderPage(query)

    expect(await screen.findByLabelText('Crop')).toHaveValue('')
    expect(screen.getAllByRole('heading', { level: 3 })).toHaveLength(3)
  })

  it('has no choice when there is only one crop', async () => {
    crops = [beans, oldBeans]
    renderPage()

    await year('2020')
    expect(screen.queryByLabelText('Crop')).not.toBeInTheDocument()
  })

  it('says how crops come here when there are none', async () => {
    crops = []
    renderPage()

    expect(await screen.findByText('No previous crops yet')).toBeInTheDocument()
  })

  it.each([401, 403])('asks to sign in as a farmer (%i)', async (code) => {
    status = code
    renderPage()

    expect(await screen.findByText('Sign in as a farmer')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('can try again, and keeps the crops when only a reload fails', async () => {
    status = 400
    const { client } = renderPage()
    const retry = await screen.findByRole('button', { name: 'Try again' })
    status = 200
    await userEvent.click(retry)
    await year('2020')
    expect(screen.queryByText('Your previous crops could not be loaded')).not.toBeInTheDocument()

    status = 400
    await act(() => client.invalidateQueries({ queryKey: ['crops', 'crop-cycles'] }))
    expect(await screen.findByText('Your previous crops could not be loaded')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Test carrot' })).toBeInTheDocument()
  })

  it('is in Sinhala', async () => {
    act(() => usePreferencesStore.setState({ language: 'si' }))
    crops = [beans]
    renderPage()

    expect(await screen.findByRole('heading', { name: 'පරීක්ෂණ බෝංචි' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'පෙර බෝග' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '2020 වසරේ සිටුවූ බෝග' })).toBeInTheDocument()
  })
})
