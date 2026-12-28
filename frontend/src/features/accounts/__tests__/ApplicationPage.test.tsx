import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import type { Application } from '../api/application'
import { ApplicationPage } from '../pages/ApplicationPage'

// Made-up people only (docs/rules/README.md)
const dealer: Application = {
  role: 'DEALER',
  fullName: 'Test Dealer',
  dealer: { businessName: 'Test Agro', registrationNumber: 'TEST-REG-1', districtId: 4 },
  fileIds: [],
  verification: { status: 'PENDING' },
}

const officer: Application = {
  role: 'OFFICER',
  fullName: 'Test Officer',
  officer: { officerNumber: 'TEST-OFF-1', districtId: 4, serviceArea: 'Test Division' },
  fileIds: [3],
  verification: { status: 'REJECTED', reason: 'ID card not readable' },
}

let application: Application | null
let requests: { method: string; path: string; body?: unknown }[]
let saveAnswer: () => Response
let uploadAnswer: () => Response | Promise<Response>

const json = (status: number, body: unknown) => Response.json(body, { status })

beforeEach(() => {
  application = dealer
  requests = []
  uploadAnswer = () => json(201, { fileId: 7 })
  saveAnswer = () => json(200, { ...dealer, verification: { status: 'PENDING' } })
  useSessionStore.getState().signIn('token-1', { id: 1, fullName: 'Test Person', roles: [] })
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (path === '/api/accounts/register/form-options') {
      return json(200, { districts: [{ id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' }] })
    }
    if (path === '/api/accounts/auth/refresh') {
      requests.push({ method, path })
      return json(200, { accessToken: 'token-2', user: { id: 1, roles: [application?.role] } })
    }
    if (String(path).startsWith('/api/shared/files')) {
      return method === 'POST' ? uploadAnswer() : json(200, { url: '/signed-link' })
    }
    if (method === 'GET') {
      return application ? json(200, application) : json(404, { status: 404, code: 'NOT_FOUND' })
    }
    requests.push({ method, path, body: JSON.parse(String(init?.body)) })
    return saveAnswer()
  })
  // jsdom has no object URLs
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ApplicationPage />
    </QueryClientProvider>,
  )
}

describe('My application (ATC-008)', () => {
  it('says that the account waits and the tools are locked', async () => {
    renderPage()

    expect(await screen.findByText('Waiting for approval')).toBeInTheDocument()
    expect(screen.getByText('Pending')).toBeInTheDocument()
    expect(screen.getByText('TEST-REG-1')).toBeInTheDocument()
    expect(await screen.findByText('Kandy')).toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('shows the reason of a refusal and the documents', async () => {
    application = officer
    renderPage()

    expect(await screen.findByText('Reason: ID card not readable')).toBeInTheDocument()
    expect(screen.getByText('Rejected')).toBeInTheDocument()
    expect(screen.getByText('Test Division')).toBeInTheDocument()
    expect(await screen.findByRole('img', { name: 'Document 1' })).toBeInTheDocument()
  })

  it('shows why an approval was removed, and the rules (ATC-091)', async () => {
    application = { ...dealer, verification: { status: 'REMOVED', reason: 'Details are not true' } }
    renderPage()

    expect(await screen.findByText('Reason: Details are not true')).toBeInTheDocument()
    expect(screen.getByText('How we verify')).toBeInTheDocument()
  })

  it('sends corrected details and photos, and waits again', async () => {
    application = { ...dealer, verification: { status: 'REJECTED', reason: 'Wrong number' } }
    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Correct and ask again' }))
    await waitFor(() => expect(screen.getByLabelText('District of the business')).toHaveValue('4'))
    const number = screen.getByLabelText('Business registration number')
    await userEvent.clear(number)
    await userEvent.click(screen.getByRole('button', { name: 'Save and ask for approval' }))
    expect(await screen.findByText('Enter the business registration number.')).toBeInTheDocument()

    await userEvent.type(number, 'TEST-REG-2')
    await userEvent.upload(
      screen.getByLabelText('Photos of documents', { selector: 'input' }),
      new File(['x'], 'photo.jpg', { type: 'image/jpeg' }),
    )
    await screen.findByRole('img', { name: 'Photo 1' })
    await userEvent.click(screen.getByRole('button', { name: 'Save and ask for approval' }))

    expect(await screen.findByText('Waiting for approval')).toBeInTheDocument()
    expect(requests).toEqual([
      {
        method: 'PUT',
        path: '/api/accounts/application/dealer',
        body: {
          fullName: 'Test Dealer',
          profile: { businessName: 'Test Agro', registrationNumber: 'TEST-REG-2', districtId: 4 },
          fileIds: [7],
        },
      },
    ])
  })

  it('cannot be sent while a photo is still uploading', async () => {
    let finish = (_: Response) => {}
    uploadAnswer = () => new Promise((done) => (finish = done))
    application = { ...dealer, verification: { status: 'REJECTED', reason: 'Wrong number' } }
    renderPage()
    await userEvent.click(await screen.findByRole('button', { name: 'Correct and ask again' }))
    const send = screen.getByRole('button', { name: 'Save and ask for approval' })
    await waitFor(() => expect(send).toBeEnabled())

    await userEvent.upload(
      screen.getByLabelText('Photos of documents', { selector: 'input' }),
      new File(['x'], 'photo.jpg', { type: 'image/jpeg' }),
    )
    await waitFor(() => expect(send).toBeDisabled())

    finish(json(201, { fileId: 7 }))
    await waitFor(() => expect(send).toBeEnabled())
  })

  it('says so when a photo is no longer there', async () => {
    saveAnswer = () => json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'fileIds' }] })
    renderPage()

    await userEvent.click(
      await screen.findByRole('button', { name: 'Change details or add photos' }),
    )
    await waitFor(() => expect(screen.getByLabelText('District of the business')).toHaveValue('4'))
    await userEvent.click(screen.getByRole('button', { name: 'Save and ask for approval' }))

    expect(
      await screen.findByText('A photo is no longer there. Remove it and add it again.'),
    ).toBeInTheDocument()
  })

  it('gets the new role as soon as the account is approved', async () => {
    application = { ...dealer, verification: { status: 'APPROVED' } }
    renderPage()

    expect(await screen.findByText('Your account is approved')).toBeInTheDocument()
    await waitFor(() => expect(useSessionStore.getState().user?.roles).toEqual(['DEALER']))
    expect(requests).toEqual([{ method: 'POST', path: '/api/accounts/auth/refresh' }])
    expect(
      screen.queryByRole('button', { name: 'Change details or add photos' }),
    ).not.toBeInTheDocument()
  })

  it('helps a user without a role who never applied', async () => {
    application = null
    renderPage()

    expect(await screen.findByText('There is no application for this account')).toBeInTheDocument()
  })
})
