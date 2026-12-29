import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { AdminGuidanceArticle } from '../api/queries'
import { officerGuidanceRoutes } from '../routes'

const API = '/api/guidance/articles/mine'

// Made-up crops and test text only, never real farming advice (docs/rules/README.md)
const draft: AdminGuidanceArticle = {
  id: 5,
  status: 'DRAFT',
  articleType: 'ADVISORY',
  topic: 'PLANTING',
  language: 'EN',
  title: 'Test local advice',
  body: 'Test step one.\nTest step two.',
  sourceName: 'Test source',
  districtIds: [4],
  updatedAt: '2026-12-01T03:00:00Z',
}

/** The article the fake server keeps, and what the page sent to change it. */
let saved: AdminGuidanceArticle
let changes: { request: string; body: unknown }[]
let refusal: { status: number; detail: string } | undefined

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

function server(path: string, init?: RequestInit): Response {
  const method = init?.method ?? 'GET'
  if (!path.startsWith(API)) {
    return json(403, { status: 403 })
  }
  if (path.endsWith('/form-options')) {
    return json(200, {
      crops: [{ id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' }],
      districts: [{ id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' }],
      officerTopics: [],
    })
  }
  if (method !== 'GET') {
    const body: unknown = init?.body ? JSON.parse(String(init.body)) : undefined
    changes.push({ request: `${method} ${path.replace(API, '')}`, body })
    if (refusal) {
      return json(refusal.status, refusal)
    }
    saved = path.endsWith('/submit')
      ? { ...saved, status: 'IN_REVIEW', reviewNote: undefined }
      : { ...draft, ...(body as Partial<AdminGuidanceArticle>) }
    return json(200, saved)
  }
  return path.startsWith(`${API}?`)
    ? json(200, { items: [saved], page: 0, size: 20, totalItems: 1, totalPages: 1 })
    : json(200, saved)
}

beforeEach(() => {
  saved = draft
  changes = []
  refusal = undefined
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => server(String(path), init))
  usePreferencesStore.setState({ language: 'en' })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/guidance/mine', children: officerGuidanceRoutes }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

describe('Advice of an officer (ATC-041)', () => {
  it('lists their own advice, with the reason when it was sent back', async () => {
    saved = { ...draft, reviewNote: 'Name the area.' }
    renderAt('/guidance/mine')

    expect(await screen.findByRole('link', { name: 'Test local advice' })).toHaveAttribute(
      'href',
      '/guidance/mine/5',
    )
    expect(screen.getByText('Sent back: Name the area.')).toBeInTheDocument()
  })

  it('writes a draft for a district and sends it for review', async () => {
    const user = userEvent.setup()
    const router = renderAt('/guidance/mine/new')

    await user.click(await screen.findByRole('checkbox', { name: 'Kandy' }))
    await user.selectOptions(screen.getByLabelText(/Topic/), 'PLANTING')
    await user.type(screen.getByLabelText(/Title/), 'My test advice')
    await user.type(screen.getByLabelText(/Steps/), 'Test step.')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/guidance/mine/5'))
    expect(changes[0]).toMatchObject({
      request: 'POST ',
      body: { title: 'My test advice', districtIds: [4] },
    })
  })

  it('shows why a draft was sent back, and sends it again', async () => {
    saved = { ...draft, reviewNote: 'Name the area.' }
    renderAt('/guidance/mine/5')

    expect(await screen.findByText('Name the area.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Send for review' }))

    expect(await screen.findByText(/An administrator is checking it/)).toBeInTheDocument()
    expect(changes.map((change) => change.request)).toEqual(['POST /5/submit'])
  })

  it.each(['IN_REVIEW', 'PUBLISHED', 'ARCHIVED'] as const)(
    'only shows advice that is %s, without a form or a review step',
    async (status) => {
      saved = { ...draft, status }
      renderAt('/guidance/mine/5')

      expect(await screen.findByText('Test step two.')).toBeInTheDocument()
      expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
      expect(screen.queryByRole('button')).not.toBeInTheDocument()
    },
  )

  it('asks to save changes before the draft is sent, so they are not lost', async () => {
    renderAt('/guidance/mine/5')

    await userEvent.type(await screen.findByLabelText(/Title/), ' changed')

    expect(screen.getByRole('button', { name: 'Send for review' })).toBeDisabled()
    expect(screen.getByText(/Save your changes before sending/)).toBeInTheDocument()
  })

  it('says what the server says when it is no draft any more', async () => {
    refusal = { status: 409, detail: 'This advice was sent for review.' }
    renderAt('/guidance/mine/5')

    await userEvent.click(await screen.findByRole('button', { name: 'Send for review' }))

    expect(await screen.findByText('This advice was sent for review.')).toBeInTheDocument()
  })
})
