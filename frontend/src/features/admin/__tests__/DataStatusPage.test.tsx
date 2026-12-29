import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type {
  DistrictForecastStatus,
  ImportProblemList,
  LatestPriceImport,
} from '../api/dataStatusQueries'
import { DataStatusPage } from '../pages/DataStatusPage'

// Made-up imports
const harti: LatestPriceImport = {
  sourceCode: 'HARTI',
  sourceName: 'Test institute',
  updateFrequency: 'DAILY',
  reportDate: '2026-12-23',
  pricesSaved: 161,
  savedAt: '2026-12-23T03:40:00Z',
}
const typed: LatestPriceImport = {
  sourceCode: 'ADMIN_MANUAL',
  sourceName: 'Typed report',
  updateFrequency: null,
  reportDate: null,
  pricesSaved: 0,
  savedAt: null,
}
const problems: ImportProblemList = {
  items: [
    {
      id: 8,
      sourceName: 'Test institute',
      reportDate: '2026-12-22',
      method: 'FILE_UPLOAD',
      status: 'PARTIAL',
      rowsImported: 160,
      rowsRejected: 2,
      finishedAt: '2026-12-22T03:40:00Z',
      errors: ['Line 14: No market is called this.', 'Line 15: The unit is empty.'],
    },
  ],
  page: 0,
  size: 20,
  totalItems: 21,
  totalPages: 2,
}
const weather: DistrictForecastStatus[] = [
  { districtId: 4, fetchedAt: '2026-12-24T03:30:00Z', state: 'OK' },
  { districtId: 6, fetchedAt: '2026-12-20T03:30:00Z', state: 'NOT_IN_USE' },
  { districtId: 7, fetchedAt: '2026-12-22T12:30:00Z', state: 'LATE', placesInUse: 3 },
]

let answers: Record<string, () => Response>
let requests: string[]

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  requests = []
  answers = {
    '/api/admin/prices/imports/latest': () => json(200, [harti, typed]),
    '/api/admin/prices/imports?page=0': () => json(200, problems),
    '/api/admin/prices/imports?page=1': () => json(200, { ...problems, page: 1 }),
    '/api/admin/weather/status': () => json(200, weather),
    '/api/shared/districts': () =>
      json(200, [
        { id: 4, nameEn: 'Kandy' },
        { id: 6, nameEn: 'Nuwara Eliya' },
        { id: 7, nameEn: 'Galle' },
      ]),
  }
  vi.stubGlobal('fetch', async (path: string) => {
    requests.push(path)
    return answers[path]?.() ?? json(404, { status: 404 })
  })
  // Thu 24 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-24T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderPage() {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter>
        <DataStatusPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** The card with this title */
const card = (name: string) =>
  within(screen.getByRole('heading', { name }).closest('section') as HTMLElement)

/** The tile that has this text */
const rowOf = async (text: string) =>
  within((await screen.findByText(text)).closest('li') as HTMLElement)

describe('Data status (ATC-094)', () => {
  it('shows the newest report of each price source', async () => {
    renderPage()

    const source = await rowOf('Test institute')
    expect(source.getByText('Up to date')).toBeInTheDocument()
    expect(source.getByText('Newest report: Wed 23 Dec. Prices saved: 161.')).toBeInTheDocument()
    expect(source.getByText('Wed 23 Dec, 9:10 am')).toBeInTheDocument()
    expect((await rowOf('Typed report')).getByText('No prices yet')).toBeInTheDocument()
  })

  it.each([
    // The same limits as on the farmers' price list: 7 days for a daily source
    ['DAILY', '2026-12-17', 'Up to date'],
    ['DAILY', '2026-12-16', 'Old'],
    ['WEEKLY', '2026-12-16', 'Up to date'],
  ] as const)('a %s report of %s is "%s"', async (updateFrequency, reportDate, label) => {
    answers['/api/admin/prices/imports/latest'] = () =>
      // Saved today: the report date counts, not the upload
      json(200, [{ ...harti, updateFrequency, reportDate, savedAt: '2026-12-24T03:40:00Z' }])
    renderPage()

    expect((await rowOf('Test institute')).getByText(label)).toBeInTheDocument()
  })

  it('shows late districts first and only counts the ones without crops', async () => {
    renderPage()

    expect((await rowOf('Galle')).getByText('Late')).toBeInTheDocument()
    const list = card('Weather forecasts')
    expect(list.getAllByRole('listitem').map((row) => row.textContent)).toEqual([
      expect.stringContaining('Galle'),
      expect.stringContaining('Kandy'),
    ])
    expect(list.getByText(/The server log shows the reason/)).toBeInTheDocument()
    expect(list.getByText(/not refreshed: 1$/)).toBeInTheDocument()
    expect(screen.queryByText('Nuwara Eliya')).not.toBeInTheDocument()
  })

  it('lists the imports with their errors, how to fix them, and the next page', async () => {
    renderPage()

    const problem = await rowOf('Report of Tue 22 Dec')
    expect(problem.getByText('Partly saved')).toBeInTheDocument()
    expect(problem.getByText('160 saved, 2 rejected')).toBeInTheDocument()
    expect(problem.getByText(/File upload · Tue 22 Dec, 9:10 am/)).toBeInTheDocument()
    expect(problem.getByText('Line 14: No market is called this.')).toBeInTheDocument()
    expect(screen.getByText(/upload only those lines/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to prices to fix it' })).toHaveAttribute(
      'href',
      '/admin/prices',
    )

    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    expect(requests).toContain('/api/admin/prices/imports?page=1')
  })

  it('still shows the other parts when one fails', async () => {
    answers['/api/admin/weather/status'] = () => json(500, { status: 500 })
    renderPage()

    expect(await screen.findByText('Test institute')).toBeInTheDocument()
    expect(await screen.findByText('Report of Tue 22 Dec')).toBeInTheDocument()
    expect(await card('Weather forecasts').findByText(/could not be loaded/)).toBeInTheDocument()
  })

  it('tells everybody else that it is for administrators', async () => {
    for (const path of Object.keys(answers)) answers[path] = () => json(403, { status: 403 })
    renderPage()

    expect(
      await screen.findByText('Only administrators can see the data status'),
    ).toBeInTheDocument()
    expect(screen.queryByText('Weather forecasts')).not.toBeInTheDocument()
  })
})
