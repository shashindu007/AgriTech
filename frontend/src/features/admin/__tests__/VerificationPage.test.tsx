import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { VerificationItem } from '../api/verificationQueries'
import { VerificationPage } from '../pages/VerificationPage'

// Made-up people
const dealer: VerificationItem = {
  id: 7,
  role: 'DEALER',
  fullName: 'Test Dealer',
  email: 'dealer@example.com',
  phone: '+94112345678',
  requestedAt: '2026-12-22T03:40:00Z',
  businessName: 'Test Agro',
  registrationNumber: 'TEST-REG-1',
  districtId: 1,
  fileIds: [],
  own: false,
}

const pageOf = (items: VerificationItem[]) => ({
  items,
  page: 0,
  size: 10,
  totalItems: items.length,
  totalPages: items.length ? 1 : 0,
})

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

const WAITING = '/api/admin/verifications?type=DEALER_OFFICER&status=PENDING&page=0'
const VERIFIED = '/api/admin/verifications?type=DEALER_OFFICER&status=APPROVED&page=0'

let answers: Record<string, () => Response>
let posts: { path: string; body: unknown }[]

beforeEach(() => {
  posts = []
  answers = {
    [WAITING]: () => json(200, pageOf([dealer])),
    [VERIFIED]: () => json(200, pageOf([dealer])),
    '/api/admin/verifications/counts': () =>
      json(200, { dealersAndOfficers: 1, farmers: 2, buyers: 0 }),
    '/api/admin/master-lists/districts': () =>
      json(200, [{ id: 1, nameEn: 'Test District', nameSi: null, nameTa: null }]),
  }
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      posts.push({ path, body: init.body ? JSON.parse(String(init.body)) : null })
      return answers[path]?.() ?? new Response(null, { status: 204 })
    }
    return answers[path]?.() ?? json(404, { status: 404 })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage(address = '/admin/verifications') {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter initialEntries={[address]}>
        <VerificationPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const list = () => screen.findByRole('list', { name: 'Requests' })

describe('VerificationPage', () => {
  it('shows who waits, with the details and the rules', async () => {
    renderPage()

    const requests = await list()
    expect(within(requests).getByText('Test Dealer')).toBeInTheDocument()
    expect(within(requests).getByText('TEST-REG-1')).toBeInTheDocument()
    expect(await within(requests).findByText('Test District')).toBeInTheDocument()
    expect(requests).toHaveTextContent('No photo of a document')
    expect(await screen.findByRole('button', { name: 'Dealers and officers (1)' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByText('How we verify')).toBeInTheDocument()
  })

  it('approves only after a second tap', async () => {
    renderPage()
    const requests = await list()

    await userEvent.click(within(requests).getByRole('button', { name: 'Approve' }))
    expect(requests).toHaveTextContent('Approve Test Dealer?')
    expect(posts).toHaveLength(0)

    await userEvent.click(within(requests).getByRole('button', { name: 'Yes, approve' }))
    expect(await screen.findByText('Test Dealer is approved.')).toBeInTheDocument()
    expect(posts).toEqual([{ path: '/api/admin/verifications/7/approve', body: null }])
  })

  it('needs a reason to reject, and offers common ones', async () => {
    renderPage()
    const requests = await list()

    await userEvent.click(within(requests).getByRole('button', { name: 'Reject' }))
    await userEvent.click(within(requests).getByRole('button', { name: 'Reject Test Dealer' }))
    expect(await within(requests).findByText('Write the reason.')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await userEvent.click(
      within(requests).getByRole('button', { name: 'Some details are missing.' }),
    )
    await userEvent.click(within(requests).getByRole('button', { name: 'Reject Test Dealer' }))
    expect(await screen.findByText('Test Dealer is rejected.')).toBeInTheDocument()
    expect(posts).toEqual([
      {
        path: '/api/admin/verifications/7/reject',
        body: { reason: 'Some details are missing.' },
      },
    ])
  })

  it('removes a badge with a reason from the verified list', async () => {
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Verified' }))
    const requests = await list()

    await userEvent.click(within(requests).getByRole('button', { name: 'Remove badge' }))
    expect(requests).toHaveTextContent('Their tools are locked')
    await userEvent.type(within(requests).getByLabelText('Reason'), 'Test reason')
    await userEvent.click(within(requests).getByRole('button', { name: 'Remove the badge' }))

    expect(await screen.findByText('The badge of Test Dealer is removed.')).toBeInTheDocument()
    expect(posts).toEqual([
      { path: '/api/admin/verifications/7/remove', body: { reason: 'Test reason' } },
    ])
  })

  it('shows farmers in their own tab, checked by phone and not with documents', async () => {
    const farmer: VerificationItem = {
      id: 8,
      role: 'FARMER',
      fullName: 'Test Farmer',
      requestedAt: '2026-12-22T03:40:00Z',
      districtId: 1,
      village: 'Test Village',
      farmingSince: 2010,
      fileIds: [],
      own: false,
    }
    answers['/api/admin/verifications?type=FARMER&status=PENDING&page=0'] = () =>
      json(200, pageOf([farmer]))
    answers['/api/admin/verifications?type=FARMER&status=APPROVED&page=0'] = () =>
      json(200, pageOf([farmer]))
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Farmers (2)' }))
    expect(await screen.findByText('Test Farmer')).toBeInTheDocument()
    const requests = await list()
    expect(within(requests).getByText('Test Village')).toBeInTheDocument()
    expect(within(requests).getByText('2010')).toBeInTheDocument()
    expect(requests).toHaveTextContent('No phone number')
    expect(requests).not.toHaveTextContent('No photo of a document')

    await userEvent.click(screen.getByRole('button', { name: 'Verified' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Remove badge' }))
    expect(await list()).not.toHaveTextContent('Their tools are locked')
  })

  it('cannot approve a buyer without a phone number', async () => {
    answers['/api/admin/verifications?type=BUYER&status=PENDING&page=0'] = () =>
      json(200, pageOf([{ ...dealer, role: 'BUYER', phone: undefined }]))
    renderPage('/admin/verifications?type=BUYER')
    const requests = await list()

    expect(requests).toHaveTextContent('No phone number')
    expect(within(requests).queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
    expect(within(requests).getByRole('button', { name: 'Reject' })).toBeInTheDocument()
  })

  it('does not show the old list under another tab', async () => {
    renderPage()
    await list()
    vi.stubGlobal('fetch', () => new Promise(() => {}))

    await userEvent.click(screen.getByRole('button', { name: 'Verified' }))

    expect(screen.getByRole('status')).toBeInTheDocument()
    expect(screen.queryByText('Test Dealer')).not.toBeInTheDocument()
  })

  it('goes to the last page when the page in the address is gone', async () => {
    answers['/api/admin/verifications?type=DEALER_OFFICER&status=PENDING&page=1'] = () =>
      json(200, { items: [], page: 1, size: 10, totalItems: 1, totalPages: 1 })
    renderPage('/admin/verifications?page=2')

    expect(within(await list()).getByText('Test Dealer')).toBeInTheDocument()
  })

  it('has no buttons on my own request', async () => {
    answers[WAITING] = () => json(200, pageOf([{ ...dealer, own: true }]))
    renderPage()
    const requests = await list()

    expect(requests).toHaveTextContent('This is your own request')
    expect(within(requests).queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
  })

  it('says when the request changed in the meantime', async () => {
    answers['/api/admin/verifications/7/approve'] = () => json(409, { status: 409 })
    renderPage()
    const requests = await list()

    await userEvent.click(within(requests).getByRole('button', { name: 'Approve' }))
    await userEvent.click(within(requests).getByRole('button', { name: 'Yes, approve' }))

    expect(await screen.findByText(/changed or was decided already/)).toBeInTheDocument()
  })
})
