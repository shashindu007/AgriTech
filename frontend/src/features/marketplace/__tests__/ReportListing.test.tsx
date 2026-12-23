import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { FoundListing } from '../api/queries'
import { marketplaceRoutes } from '../routes'

// Made-up listing
const beans: FoundListing = {
  id: 7,
  listingKind: 'HARVESTED',
  crop: { nameEn: 'Test beans' },
  quantityAvailable: 60,
  unit: { nameEn: 'Kilogram' },
  readyDate: '2020-12-20',
  district: { nameEn: 'Kandy' },
}
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let sent: unknown[]
let answer: () => Response

beforeEach(() => {
  sent = []
  answer = () => json(201, { id: 1 })
  vi.stubGlobal('fetch', async (path: string, options: RequestInit) => {
    const { pathname } = new URL(String(path), 'http://localhost')
    if (options.method === 'POST' && pathname === '/api/admin/reports') {
      sent.push(JSON.parse(String(options.body)))
      return answer()
    }
    if (pathname !== '/api/marketplace/listings') return json(404, { status: 404 })
    return json(200, { items: [beans], totalItems: 1, totalPages: 1 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  onlineManager.setOnline(true)
})

async function openForm() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: 'market', children: marketplaceRoutes }], {
    initialEntries: ['/market'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await userEvent.click(await screen.findByRole('button', { name: 'Report: Test beans' }))
}

const choose = (label: string, option: string) =>
  userEvent.selectOptions(screen.getByLabelText(label), option)
const send = () => userEvent.click(screen.getByRole('button', { name: 'Send report' }))

describe('report a listing or its seller (ATC-062)', () => {
  it('sends the reason and shows a confirmation', async () => {
    await openForm()
    expect(screen.getByLabelText('What do you want to report?')).toHaveFocus()
    await choose('Reason', 'Fake listing or seller')
    await send()

    expect(await screen.findByText('We received your report')).toBeInTheDocument()
    expect(sent).toEqual([{ listingId: 7, subject: 'LISTING', reason: 'FAKE', details: null }])
    expect(screen.queryByRole('button', { name: /^Report/ })).not.toBeInTheDocument()
  })

  it('reports the seller, with what happened', async () => {
    await openForm()
    await choose('What do you want to report?', 'The seller of this listing')
    await choose('Reason', 'Rude or abusive words')
    await userEvent.type(screen.getByLabelText('What happened? (optional)'), ' Rude notes. ')
    await send()

    expect(await screen.findByText('We received your report')).toBeInTheDocument()
    expect(sent).toEqual([
      { listingId: 7, subject: 'SELLER', reason: 'ABUSE', details: 'Rude notes.' },
    ])
  })

  it('needs a reason', async () => {
    await openForm()
    await send()

    expect(await screen.findByText('Choose the reason.')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('needs an explanation for something else', async () => {
    await openForm()
    await choose('Reason', 'Something else')
    await userEvent.type(screen.getByLabelText('What is wrong?'), '   ')
    await send()

    expect(await screen.findByText('Write what is wrong.')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('limits the text to 1000 characters', async () => {
    await openForm()
    await choose('Reason', 'Fake listing or seller')
    await userEvent.click(screen.getByLabelText('What happened? (optional)'))
    await userEvent.paste('a'.repeat(1001))
    await send()

    expect(
      await screen.findByText('Keep the text to 1000 characters or fewer.'),
    ).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it.each([
    [400, 'VALIDATION_FAILED', /^The server did not accept the report/],
    [401, 'UNAUTHORIZED', /^Sign in to send a report/],
    [404, 'NOT_FOUND', /^This listing is no longer active/],
    [409, 'REPORT_EXISTS', /^You already reported this/],
    [409, 'CONFLICT', /^This is your own listing/],
    [500, 'INTERNAL_ERROR', /^Your report could not be sent/],
  ])('explains the answer %i %s and keeps the form', async (status, code, message) => {
    answer = () => json(status, { status, code })
    await openForm()
    await choose('Reason', 'Fake listing or seller')
    await send()

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(screen.getByLabelText('Reason')).toHaveValue('FAKE')
  })

  it('fails with a message without internet, and does not send the report later', async () => {
    await openForm()
    await choose('Reason', 'Fake listing or seller')
    act(() => onlineManager.setOnline(false))
    answer = () => {
      throw new TypeError('Failed to fetch')
    }
    await send()
    expect(await screen.findByRole('alert')).toHaveTextContent(/^Your report could not be sent/)

    await act(async () => {
      onlineManager.setOnline(true)
      await Promise.resolve()
    })
    expect(sent).toHaveLength(1)
  })

  it('closes without sending, and the focus goes back to the button', async () => {
    await openForm()
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByRole('button', { name: 'Report: Test beans' })).toHaveFocus()
    expect(sent).toEqual([])
  })
})
