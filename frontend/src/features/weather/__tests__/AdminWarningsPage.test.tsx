import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminWeatherWarning } from '../api/queries'
import { toFieldValue, toInstant } from '../components/sriLankaTime'
import { AdminWarningsPage } from '../pages/AdminWarningsPage'

const districts = [
  { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර', active: true },
  { id: 6, nameEn: 'Nuwara Eliya', nameSi: 'නුවරඑළිය', active: true },
]

// Made-up warnings. District 9 was deactivated after the warning was entered.
const active: AdminWeatherWarning = {
  id: 1,
  source: 'DEPT_OF_METEOROLOGY',
  severity: 'WATCH',
  titleEn: 'Heavy rain',
  titleSi: 'තද වැසි',
  messageEn: 'Test message.',
  messageSi: 'පරීක්ෂණ පණිවිඩය.',
  sourceUrl: null,
  issuedAt: '2026-12-20T03:30:00Z',
  validUntil: '2026-12-21T03:30:00Z',
  districtIds: [4, 9],
  active: true,
  version: 3,
}
const over: AdminWeatherWarning = { ...active, id: 2, titleEn: 'Old wind', active: false }

type Sent = { method: string; path: string; body: Record<string, unknown> }
let sent: Sent[]
let listed: AdminWeatherWarning[]
let answer: () => Response
let listStatus: number

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  sent = []
  listed = [active, over]
  listStatus = 200
  answer = () => json(200, active)
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (path.includes('/districts')) {
      return json(200, districts)
    }
    if (method === 'GET') {
      return json(listStatus, { items: listed, page: 0, size: 20, totalItems: 2, totalPages: 1 })
    }
    sent.push({ method, path, body: JSON.parse(String(init?.body)) })
    return answer()
  })
  // 20 Dec, 10:00 in Sri Lanka. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-20T04:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminWarningsPage />
    </QueryClientProvider>,
  )
}

const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } })

async function fillNewWarning() {
  await screen.findByRole('button', { name: 'Add warning' })
  type('How serious is it?', 'WARNING')
  type('Title in English', ' Strong wind ')
  type('Title in Sinhala', 'තද සුළං')
  type('Message in English', 'Test')
  type('Message in Sinhala', 'පරීක්ෂණය')
  type('Issued at', '2026-12-20T09:00')
  type('Valid until', '2026-12-20T18:00')
  await userEvent.click(screen.getByRole('checkbox', { name: 'Kandy' }))
}

const row = async (title: string) =>
  within((await screen.findByText(title)).closest('li') as HTMLElement)

describe('Official warnings for administrators', () => {
  it('sends a new warning with its Sri Lanka times and clears the form', async () => {
    renderPage()
    await fillNewWarning()
    await userEvent.click(screen.getByRole('button', { name: 'Add warning' }))

    expect(await screen.findByText(/The warning is added/)).toBeInTheDocument()
    expect(sent).toEqual([
      {
        method: 'POST',
        path: '/api/admin/weather/warnings',
        body: {
          severity: 'WARNING',
          titleEn: 'Strong wind',
          titleSi: 'තද සුළං',
          messageEn: 'Test',
          messageSi: 'පරීක්ෂණය',
          sourceUrl: null,
          issuedAt: '2026-12-20T03:30:00.000Z',
          validUntil: '2026-12-20T12:30:00.000Z',
          districtIds: [4],
        },
      },
    ])
    expect(screen.getByLabelText('Title in English')).toHaveValue('')
  })

  it('says what is missing and sends nothing', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Add warning' }))

    expect(await screen.findByText('Choose how serious it is.')).toBeInTheDocument()
    expect(screen.getAllByText('Enter the title.')).toHaveLength(2)
    expect(screen.getAllByText('Enter the date and time.')).toHaveLength(2)
    expect(screen.getByText('Choose at least one district.')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each([
    ['Issued at', '2026-12-20T10:01', 'The issue time cannot be in the future.'],
    ['Valid until', '2026-12-20T09:00', 'The end time must be after the issue time.'],
    ['Issued at', '20262-12-20T09:00', /Enter a correct date and time/],
    ['Valid until', '20262-12-20T18:00', /Enter a correct date and time/],
    ['Valid until', '2026-12-20T09:59', 'The end time must be in the future.'],
    ['Link to the official page (optional)', 'example.com', /Enter a link that starts with/],
  ])('refuses %s = %s', async (label, value, message) => {
    renderPage()
    await fillNewWarning()
    type(label, value)
    await userEvent.click(screen.getByRole('button', { name: 'Add warning' }))

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('can choose every district at once', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Choose all districts' }))

    expect(screen.getByRole('checkbox', { name: 'Kandy' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Nuwara Eliya' })).toBeChecked()
  })

  it('marks the field the server refused and keeps what was typed', async () => {
    answer = () =>
      json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'districtIds', message: 'x' }] })
    renderPage()
    await fillNewWarning()
    await userEvent.click(screen.getByRole('button', { name: 'Add warning' }))

    expect(await screen.findByText(/This value was not accepted/)).toBeInTheDocument()
    expect(screen.getByLabelText('Title in English')).toHaveValue(' Strong wind ')
  })

  it('only offers changes for a warning that farmers still see', async () => {
    renderPage()

    expect((await row('Heavy rain')).getByRole('button', { name: 'Correct' })).toBeInTheDocument()
    expect((await row('Heavy rain')).getByText(/District 9 \(deactivated\)/)).toBeInTheDocument()
    expect((await row('Old wind')).getByText('Over')).toBeInTheDocument()
    expect((await row('Old wind')).queryByRole('button')).not.toBeInTheDocument()
  })

  it('corrects a warning only with a reason, and keeps its times and districts', async () => {
    listed = [active]
    renderPage()
    const item = await row('Heavy rain')
    await userEvent.click(item.getByRole('button', { name: 'Correct' }))
    fireEvent.change(item.getByLabelText('Title in English'), { target: { value: 'Rain' } })
    await userEvent.click(item.getByRole('button', { name: 'Save correction' }))
    expect(await item.findByText('Enter a reason.')).toBeInTheDocument()
    expect(sent).toEqual([])

    await userEvent.type(item.getByLabelText('Why is it corrected?'), 'Typing mistake')
    await userEvent.click(item.getByRole('button', { name: 'Save correction' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({
      method: 'PUT',
      path: '/api/admin/weather/warnings/1',
      body: {
        titleEn: 'Rain',
        reason: 'Typing mistake',
        issuedAt: '2026-12-20T03:30:00.000Z',
        districtIds: [4, 9],
        version: 3,
      },
    })
  })

  it('sends the version that was opened, also when the list has a newer one', async () => {
    listed = [active]
    answer = () => json(409, { code: 'CONFLICT', detail: 'Changed' })
    renderPage()
    const item = await row('Heavy rain')
    await userEvent.click(item.getByRole('button', { name: 'Correct' }))
    await userEvent.type(item.getByLabelText('Why is it corrected?'), 'Typing mistake')

    // Another administrator adds a district. The refused save loads the list again.
    listed = [{ ...active, districtIds: [4, 6, 9], version: 4 }]
    await userEvent.click(item.getByRole('button', { name: 'Save correction' }))
    expect(await item.findByRole('alert')).toHaveTextContent('Another administrator changed')
    expect(await item.findByText(/Kandy, Nuwara Eliya, District 9/)).toBeInTheDocument()

    // The form still has the old values, so saving it again must be refused again
    await userEvent.click(item.getByRole('button', { name: 'Save correction' }))
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent.map(({ body }) => body.version)).toEqual([3, 3])

    // Opened again, it has the new values and the new version
    await userEvent.click(item.getByRole('button', { name: 'Cancel' }))
    await userEvent.click(item.getByRole('button', { name: 'Correct' }))
    await userEvent.type(item.getByLabelText('Why is it corrected?'), 'Typing mistake')
    await userEvent.click(item.getByRole('button', { name: 'Save correction' }))
    await waitFor(() => expect(sent).toHaveLength(3))
    expect(sent[2].body).toMatchObject({ version: 4, districtIds: [4, 6, 9] })
  })

  it('shows the message of a warning that is over', async () => {
    renderPage()
    const item = await row('Old wind')
    expect(item.getByText('Test message.')).not.toBeVisible()

    await userEvent.click(item.getByText('Show the message'))

    expect(item.getByText('Test message.')).toBeVisible()
    expect(item.getByText('පරීක්ෂණ පණිවිඩය.')).toBeVisible()
  })

  it('ends a warning with a reason, and explains a conflict', async () => {
    answer = () => json(409, { code: 'CONFLICT', detail: 'Over' })
    renderPage()
    const item = await row('Heavy rain')
    await userEvent.click(item.getByRole('button', { name: 'End now' }))
    await userEvent.type(item.getByLabelText('Why is this warning ended?'), 'Cancelled')
    await userEvent.click(item.getByRole('button', { name: 'End now' }))

    expect(await item.findByRole('alert')).toHaveTextContent('This could not be changed')
    expect(sent).toEqual([
      {
        method: 'POST',
        path: '/api/admin/weather/warnings/1/end',
        body: { reason: 'Cancelled' },
      },
    ])
  })

  it('shows only a message to someone who is not an administrator', async () => {
    listStatus = 403
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Only administrators')
    expect(screen.queryByRole('button', { name: 'Add warning' })).not.toBeInTheDocument()
  })
})

describe('Sri Lanka time fields', () => {
  it('changes between the field and the server, also over midnight', () => {
    expect(toInstant('2026-12-22T02:00')).toBe('2026-12-21T20:30:00.000Z')
    expect(toFieldValue('2026-12-21T20:30:00Z')).toBe('2026-12-22T02:00')
    expect(toFieldValue(undefined)).toBe('')
  })
})
