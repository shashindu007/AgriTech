import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { PriceImportResult } from '../api/mutations'
import type { MarketPrice, PriceFormOptions } from '../api/queries'
import { AdminPricesPage } from '../pages/AdminPricesPage'

// Made-up crops, markets and prices only (docs/rules/README.md)
const formOptions: PriceFormOptions = {
  sources: [
    { code: 'HARTI', name: 'HARTI' },
    { code: 'ADMIN_MANUAL', name: 'Verified report entered by an administrator' },
  ],
  crops: [
    { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි', varieties: ['Green'] },
    { id: 4, nameEn: 'Carrot', varieties: [] },
  ],
  markets: [{ id: 2, name: 'Dambulla DEC', districtId: 5 }],
  units: [
    { code: 'KG', nameEn: 'Kilogram', nameSi: 'කිලෝග්‍රෑම්' },
    { code: 'PIECE', nameEn: 'Piece', nameSi: 'කෑලි' },
  ],
}

const savedBeans: MarketPrice = {
  id: 9,
  crop: { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' },
  varietyName: 'Green',
  market: { id: 2, name: 'Dambulla DEC', districtId: 5 },
  priceType: 'WHOLESALE',
  unit: { code: 'KG', nameEn: 'Kilogram' },
  priceAvgLkr: 380,
  reportDate: '2026-11-24',
  source: { code: 'HARTI', name: 'HARTI', updateFrequency: 'DAILY' },
  updatedAt: '2026-11-24T04:30:00Z',
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** Answers everything but the form lists, which are answered by formOptionsAnswer. */
let fetchMock: Mock
let formOptionsAnswer: () => Response
/** The saved prices the correction card lists; each request is kept for the tests */
let savedPrices: MarketPrice[]
let listRequests: string[]

beforeEach(() => {
  fetchMock = vi.fn()
  formOptionsAnswer = () => json(200, formOptions)
  savedPrices = []
  listRequests = []
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const address = String(path)
    if (address.endsWith('/form-options')) {
      return formOptionsAnswer()
    }
    if (address.startsWith('/api/prices/market-prices?')) {
      listRequests.push(address)
      return json(200, {
        items: savedPrices,
        page: 0,
        size: 20,
        totalItems: savedPrices.length,
        totalPages: 1,
      })
    }
    return fetchMock(path, init) as Promise<Response>
  })
  // 20:00 UTC on 24 Nov is already 25 Nov in Sri Lanka. Only Date is faked, so timers still
  // run for TanStack Query and userEvent.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-24T20:00:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/admin/prices', element: <AdminPricesPage /> }], {
    initialEntries: ['/admin/prices'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

/** The card under a heading, so a test looks only inside one form */
function card(title: string): HTMLElement {
  const section = screen.getByRole('heading', { name: title }).closest('section')
  if (!section) {
    throw new Error(`No card called ${title}`)
  }
  return section
}

const uploadCard = () => card('Upload a price file')
const entryCard = () => card('Add one price')
const correctionCard = () => card('Correct a saved price')

/** Waits until the lists have arrived and the forms can be used. */
async function ready() {
  await waitFor(() => expect(within(uploadCard()).getByLabelText('Price source')).toBeEnabled())
}

function csv(text: string, name = 'prices.csv') {
  return new File([text], name, { type: 'text/csv' })
}

describe('Admin prices page', () => {
  it('tells someone who is not an administrator that only admins can add prices', async () => {
    formOptionsAnswer = () =>
      json(403, { status: 403, code: 'FORBIDDEN', detail: 'You cannot open this page.' })
    renderPage()

    expect(await screen.findByText('Only administrators can add prices')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Upload file' })).not.toBeInTheDocument()
  })

  it('says when the lists could not be loaded and keeps the forms off', async () => {
    formOptionsAnswer = () => json(500, { status: 500, code: 'INTERNAL_ERROR' })
    renderPage()

    expect(await screen.findByText(/lists could not be loaded/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Upload file' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Save price' })).toBeDisabled()
  })

  describe('upload', () => {
    it('sends the file with the source and date, then lists each bad line', async () => {
      const result: PriceImportResult = {
        importId: 5,
        sourceCode: 'HARTI',
        reportDate: '2026-11-25',
        status: 'PARTIAL',
        rowsImported: 2,
        rowsRejected: 1,
        errors: [
          {
            line: 4,
            column: 'market',
            problem: 'UNKNOWN_MARKET',
            message: "No market is called 'Dambula'.",
          },
        ],
        errorsNotShown: 0,
      }
      fetchMock.mockResolvedValue(json(201, result))
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = uploadCard()

      await user.selectOptions(within(card).getByLabelText('Price source'), 'HARTI')
      await user.upload(within(card).getByLabelText('CSV file'), csv('crop,...\n'))
      await user.click(within(card).getByRole('button', { name: 'Upload file' }))

      expect(await within(card).findByText('Some prices saved')).toBeInTheDocument()
      const [path, init] = fetchMock.mock.calls[0] as [string, RequestInit]
      // Today in Sri Lanka is the default report date
      expect(path).toBe('/api/admin/prices/imports?sourceCode=HARTI&reportDate=2026-11-25')
      expect((init.body as FormData).get('file')).toBeInstanceOf(File)
      expect(within(card).getByText('Prices saved: 2. Lines with problems: 1.')).toBeInTheDocument()
      const table = within(card).getByRole('table', { name: 'Lines with problems' })
      const row = within(table).getAllByRole('row')[1]
      expect(row).toHaveTextContent('4')
      expect(row).toHaveTextContent('Market')
      // The problem comes from its code in the screen's language, not the server's English text
      expect(row).toHaveTextContent('This market is not in the market list.')
    })

    it('says so when every line was saved', async () => {
      fetchMock.mockResolvedValue(
        json(201, { status: 'SUCCEEDED', rowsImported: 3, rowsRejected: 0, errors: [] }),
      )
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = uploadCard()

      await user.selectOptions(within(card).getByLabelText('Price source'), 'HARTI')
      await user.upload(within(card).getByLabelText('CSV file'), csv('crop\n'))
      await user.click(within(card).getByRole('button', { name: 'Upload file' }))

      expect(await within(card).findByText('All prices saved')).toBeInTheDocument()
      expect(within(card).queryByRole('table')).not.toBeInTheDocument()
    })

    it('checks the source, the file and the date before sending', async () => {
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = uploadCard()

      await user.clear(within(card).getByLabelText('Report date'))
      await user.type(within(card).getByLabelText('Report date'), '2026-11-26')
      await user.click(within(card).getByRole('button', { name: 'Upload file' }))

      expect(await within(card).findByText('Choose a price source.')).toBeInTheDocument()
      expect(within(card).getByText('Choose the CSV file with the prices.')).toBeInTheDocument()
      expect(within(card).getByText('The report date cannot be in the future.')).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    })

    it('takes only a .csv file', async () => {
      const user = userEvent.setup({ applyAccept: false })
      renderPage()
      await ready()
      const card = uploadCard()

      await user.selectOptions(within(card).getByLabelText('Price source'), 'HARTI')
      await user.upload(within(card).getByLabelText('CSV file'), csv('a', 'prices.xlsx'))
      await user.click(within(card).getByRole('button', { name: 'Upload file' }))

      expect(await within(card).findByText(/Choose a .csv file/)).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    })

    it('explains a file the server cannot read', async () => {
      fetchMock.mockResolvedValue(json(400, { status: 400, code: 'BAD_REQUEST', detail: 'x' }))
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = uploadCard()

      await user.selectOptions(within(card).getByLabelText('Price source'), 'HARTI')
      await user.upload(within(card).getByLabelText('CSV file'), csv('crop,price\n'))
      await user.click(within(card).getByRole('button', { name: 'Upload file' }))

      expect(await within(card).findByText('The file could not be read')).toBeInTheDocument()
    })
  })

  describe('one price', () => {
    /** Sets a field with one change event: quick setup for what a test does not check. */
    function set(label: string, value: string) {
      fireEvent.change(within(entryCard()).getByLabelText(label), { target: { value } })
    }

    function fillGoodPrice() {
      set('Price source', 'HARTI')
      set('Market', 'Dambulla DEC')
      set('Crop', 'Beans')
      set('Variety', 'Green')
      set('Price type', 'WHOLESALE')
      set('Unit', 'KG')
      set('Average price (Rs)', '380')
    }

    it('sends the names, as in a price file, and says what was saved', async () => {
      fetchMock.mockResolvedValue(json(201, savedBeans))
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()

      fillGoodPrice()
      await user.click(within(card).getByRole('button', { name: 'Save price' }))

      expect(await within(card).findByText('Price saved')).toBeInTheDocument()
      const [path, init] = fetchMock.mock.calls[0] as [string, RequestInit]
      expect(path).toBe('/api/admin/prices/market-prices')
      expect(JSON.parse(init.body as string)).toEqual({
        sourceCode: 'HARTI',
        reportDate: '2026-11-25',
        crop: 'Beans',
        variety: 'Green',
        market: 'Dambulla DEC',
        priceType: 'WHOLESALE',
        unit: 'KG',
        priceMin: null,
        priceMax: null,
        priceAvg: 380,
      })
      expect(within(card).getByText(/Beans at Dambulla DEC/)).toBeInTheDocument()
      // The report fields stay for the next price; the prices are cleared
      expect(within(card).getByLabelText('Average price (Rs)')).toHaveValue('')
      expect(within(card).getByLabelText('Market')).toHaveValue('Dambulla DEC')
    })

    it('offers only the varieties of the chosen crop', async () => {
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()
      const variety = within(card).getByLabelText('Variety')

      expect(variety).toBeDisabled()
      await user.selectOptions(within(card).getByLabelText('Crop'), 'Beans')
      expect(variety).toBeEnabled()
      expect(within(variety).getByRole('option', { name: 'Green' })).toBeInTheDocument()
      await user.selectOptions(within(card).getByLabelText('Crop'), 'Carrot')
      expect(variety).toBeDisabled()
    })

    it('shows crop and unit names in Sinhala on a Sinhala screen', async () => {
      usePreferencesStore.setState({ language: 'si' })
      renderPage()

      // The one-price card, by its Sinhala title
      const entry = await waitFor(() => card('එක් මිලක් එක් කරන්න'))
      expect(await within(entry).findByRole('option', { name: 'බෝංචි' })).toHaveValue('Beans')
      expect(within(entry).getByRole('option', { name: 'කිලෝග්‍රෑම්' })).toHaveValue('KG')
    })

    it('needs at least one price', async () => {
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()

      fillGoodPrice()
      set('Average price (Rs)', '')
      await user.click(within(card).getByRole('button', { name: 'Save price' }))

      expect(await within(card).findByText(/Enter at least one price/)).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    })

    it('does not take a lowest price above the highest price', async () => {
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()

      fillGoodPrice()
      set('Average price (Rs)', '')
      set('Lowest price (Rs)', '400')
      set('Highest price (Rs)', '360')
      await user.click(within(card).getByRole('button', { name: 'Save price' }))

      expect(
        await within(card).findByText('The lowest price is above the highest price.'),
      ).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    })

    it.each([
      ['0', 'A price must be above 0.'],
      ['Rs 350', /Write only the rupees as a number/],
      ['350.555', /Write only the rupees as a number/],
    ])('does not take %s as a price', async (value, message) => {
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()

      fillGoodPrice()
      set('Average price (Rs)', value)
      await user.click(within(card).getByRole('button', { name: 'Save price' }))

      expect(await within(card).findByText(message)).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    })

    it('says when the price is already saved', async () => {
      fetchMock.mockResolvedValue(json(409, { status: 409, code: 'CONFLICT', detail: 'x' }))
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()

      fillGoodPrice()
      await user.click(within(card).getByRole('button', { name: 'Save price' }))

      expect(await within(card).findByText('Already saved')).toBeInTheDocument()
    })

    it('marks a field the server did not accept', async () => {
      fetchMock.mockResolvedValue(
        json(400, {
          status: 400,
          code: 'VALIDATION_FAILED',
          errors: [{ field: 'crop', message: "No crop is called 'Beans'." }],
        }),
      )
      const user = userEvent.setup()
      renderPage()
      await ready()
      const card = entryCard()

      fillGoodPrice()
      await user.click(within(card).getByRole('button', { name: 'Save price' }))

      expect(
        await within(card).findByText(/The server did not accept this value/),
      ).toBeInTheDocument()
      expect(within(card).getByLabelText('Crop')).toHaveAttribute('aria-invalid', 'true')
    })
  })

  describe('correction', () => {
    /** The typed-in mistake: 3800 instead of 380 */
    const mistake: MarketPrice = {
      ...savedBeans,
      priceMinLkr: 360,
      priceMaxLkr: 400,
      priceAvgLkr: 3800,
      reportDate: '2026-11-25',
    }

    function setIn(container: HTMLElement, label: string, value: string) {
      fireEvent.change(within(container).getByLabelText(label), { target: { value } })
    }

    async function openCorrection(
      user: ReturnType<typeof userEvent.setup>,
      saved: MarketPrice = mistake,
    ) {
      savedPrices = [saved]
      renderPage()
      await ready()
      const card = correctionCard()
      await user.click(
        await within(card).findByRole('button', { name: 'Correct Beans (Green) at Dambulla DEC' }),
      )
      return card
    }

    it('lists the saved prices of the report date', async () => {
      savedPrices = [mistake]
      renderPage()
      await ready()
      const card = correctionCard()

      const table = await within(card).findByRole('table', { name: 'Saved prices for this date' })
      expect(within(table).getByText('Beans (Green)')).toBeInTheDocument()
      expect(within(table).getByText(/Rs 3,800/)).toBeInTheDocument()
      // Today in Sri Lanka, from and to the same day
      expect(listRequests.at(-1)).toContain('from=2026-11-25&to=2026-11-25')
    })

    it('sends the corrected values with the reason and says it worked', async () => {
      fetchMock.mockResolvedValue(json(200, { ...mistake, priceAvgLkr: 380 }))
      const user = userEvent.setup()
      const card = await openCorrection(user)

      // The form starts with the saved values
      expect(within(card).getByLabelText('Average price (Rs)')).toHaveValue('3800')
      setIn(card, 'Average price (Rs)', '380')
      setIn(card, 'Reason for the correction', 'Typed 3800 instead of 380.')
      await user.click(within(card).getByRole('button', { name: 'Save correction' }))

      expect(await within(card).findByText('Price corrected')).toBeInTheDocument()
      const [path, init] = fetchMock.mock.calls[0] as [string, RequestInit]
      expect(path).toBe('/api/admin/prices/market-prices/9')
      expect(init.method).toBe('PATCH')
      expect(JSON.parse(init.body as string)).toEqual({
        unit: 'KG',
        priceMin: 360,
        priceMax: 400,
        priceAvg: 380,
        reason: 'Typed 3800 instead of 380.',
      })
    })

    it('keeps the unit of a saved price when it was deactivated (ATC-098)', async () => {
      fetchMock.mockResolvedValue(json(200, { ...mistake, priceAvgLkr: 380 }))
      const user = userEvent.setup()
      const card = await openCorrection(user, { ...mistake, unit: { code: 'G', nameEn: 'Gram' } })

      expect(within(card).getByLabelText('Unit')).toHaveDisplayValue('Gram')
      setIn(card, 'Average price (Rs)', '380')
      setIn(card, 'Reason for the correction', 'Typed 3800 instead of 380.')
      await user.click(within(card).getByRole('button', { name: 'Save correction' }))

      expect(await within(card).findByText('Price corrected')).toBeInTheDocument()
      const [, init] = fetchMock.mock.calls[0] as [string, RequestInit]
      expect(JSON.parse(init.body as string)).toMatchObject({ unit: 'G' })
    })

    it('needs a reason and a change before sending', async () => {
      const user = userEvent.setup()
      // A saved price that keeps every rule, so only "nothing changed" is left
      const card = await openCorrection(user, { ...mistake, priceAvgLkr: 380 })

      await user.click(within(card).getByRole('button', { name: 'Save correction' }))
      expect(await within(card).findByText('Say why the price is corrected.')).toBeInTheDocument()

      setIn(card, 'Reason for the correction', 'Check')
      await user.click(within(card).getByRole('button', { name: 'Save correction' }))
      expect(await within(card).findByText(/These are the saved values/)).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    })

    it('says when the price no longer exists', async () => {
      fetchMock.mockResolvedValue(json(404, { status: 404, code: 'NOT_FOUND' }))
      const user = userEvent.setup()
      const card = await openCorrection(user)

      setIn(card, 'Average price (Rs)', '380')
      setIn(card, 'Reason for the correction', 'Typed 3800 instead of 380.')
      await user.click(within(card).getByRole('button', { name: 'Save correction' }))

      expect(await within(card).findByText('Price not found')).toBeInTheDocument()
    })

    it('opens the correction of a price that is already saved', async () => {
      fetchMock.mockResolvedValue(json(409, { status: 409, code: 'CONFLICT', detail: 'x' }))
      const user = userEvent.setup()
      renderPage()
      await ready()
      const entry = entryCard()
      setIn(entry, 'Price source', 'HARTI')
      setIn(entry, 'Market', 'Dambulla DEC')
      setIn(entry, 'Crop', 'Beans')
      setIn(entry, 'Price type', 'WHOLESALE')
      setIn(entry, 'Unit', 'KG')
      setIn(entry, 'Average price (Rs)', '380')
      await user.click(within(entry).getByRole('button', { name: 'Save price' }))

      await user.click(
        await within(entry).findByRole('button', { name: 'Correct the saved price' }),
      )

      await waitFor(() => expect(listRequests.at(-1)).toContain('cropId=3'))
      expect(listRequests.at(-1)).toContain('marketId=2')
      expect(within(correctionCard()).getByLabelText('Crop')).toHaveValue('3')
    })
  })
})
