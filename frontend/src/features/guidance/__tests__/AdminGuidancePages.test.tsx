import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import type { AdminGuidanceArticle, AdminGuidanceSummary } from '../api/queries'
import { adminGuidanceRoutes } from '../routes'

// Made-up crops and test text only, never real farming advice (docs/rules/README.md)
const draft: AdminGuidanceArticle = {
  id: 5,
  translationGroupId: '00000000-0000-0000-0000-000000000005',
  status: 'DRAFT',
  articleType: 'GUIDE',
  crop: { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' },
  cropStage: 'PLANTING',
  topic: 'PLANTING',
  language: 'EN',
  title: 'Test planting guide',
  body: 'Test step one.\nTest step two.',
  sourceName: 'Test source',
  sourceUrl: 'https://example.org/test',
  sourcePublishedOn: '2026-10-01',
  authorId: 7,
  createdAt: '2026-12-01T03:00:00Z',
  updatedAt: '2026-12-01T03:00:00Z',
}

type Sent = { method: string; path: string; body: unknown }

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** The article the fake server keeps, every request sent, and an answer to force once. */
let saved: AdminGuidanceArticle
let sent: Sent[]
let forced: Response | undefined

/** What a step does to the article on the fake server. */
const steps: Record<string, Partial<AdminGuidanceArticle>> = {
  submit: { status: 'IN_REVIEW', reviewNote: undefined },
  publish: { status: 'PUBLISHED', reviewedBy: 7, publishedAt: '2026-12-02T03:00:00Z' },
  archive: { status: 'ARCHIVED' },
}

function server(path: string, init?: RequestInit): Response {
  const method = init?.method ?? 'GET'
  const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : undefined
  sent.push({ method, path, body })
  if (forced && method !== 'GET') {
    const answer = forced
    forced = undefined
    return answer
  }
  if (path.endsWith('/form-options')) {
    return json(200, {
      crops: [{ id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' }],
      districts: [
        { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' },
        { id: 5, nameEn: 'Matale', nameSi: 'මාතලේ' },
      ],
      officerTopics: ['PEST_DISEASE', 'SAFE_HANDLING'],
    })
  }
  if (path.startsWith('/api/admin/guidance/articles?')) {
    const summary: AdminGuidanceSummary = { ...saved }
    return json(200, { items: [summary], page: 0, size: 20, totalItems: 1, totalPages: 1 })
  }
  if (path.endsWith('/translations')) {
    saved = { ...saved, ...(body as Partial<AdminGuidanceArticle>), id: 9, status: 'DRAFT' }
    return json(201, saved)
  }
  const step = /\/(\d+)\/([a-z-]+)$/.exec(path)
  if (step) {
    const change =
      step[2] === 'send-back'
        ? { status: 'DRAFT' as const, reviewNote: String(body?.reason) }
        : step[2] === 'correct'
          ? { title: String(body?.title) }
          : steps[step[2]]
    saved = { ...saved, ...change, updatedAt: `2026-12-0${sent.length % 9}T05:00:00Z` }
    return json(200, saved)
  }
  if (method === 'POST') {
    saved = { ...draft, ...(body as Partial<AdminGuidanceArticle>), id: 9, crop: undefined }
    return json(201, saved)
  }
  if (method === 'PUT') {
    saved = { ...saved, ...(body as Partial<AdminGuidanceArticle>) }
    return json(200, saved)
  }
  return json(200, saved)
}

beforeEach(() => {
  saved = draft
  sent = []
  forced = undefined
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => server(String(path), init))
  vi.stubGlobal('scrollTo', vi.fn())
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-07T04:00:00Z'))
  usePreferencesStore.setState({ language: 'en' })
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/admin/guidance', children: adminGuidanceRoutes }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

/** The requests that change something, as "POST /5/publish". */
const changes = () =>
  sent
    .filter((request) => request.method !== 'GET')
    .map(
      (request) => `${request.method} ${request.path.replace('/api/admin/guidance/articles', '')}`,
    )

const lastBody = () => sent.filter((request) => request.method !== 'GET').at(-1)?.body

describe('Manage guidance list', () => {
  it('shows each article with its status, and filters by status for the review queue', async () => {
    saved = { ...draft, sourceName: undefined, reviewNote: 'Add the source.' }
    const router = renderAt('/admin/guidance')

    const row = (await screen.findByRole('link', { name: 'Test planting guide' })).closest('div')
    expect(row).toHaveTextContent('Draft')
    expect(row).toHaveTextContent('No source yet')
    expect(row).toHaveTextContent('Sent back: Add the source.')
    expect(screen.getByRole('link', { name: 'Test planting guide' })).toHaveAttribute(
      'href',
      '/admin/guidance/5',
    )

    await userEvent.click(screen.getByRole('button', { name: 'In review' }))

    await waitFor(() => expect(router.state.location.search).toBe('?status=IN_REVIEW'))
    await waitFor(() => expect(sent.at(-1)?.path).toContain('status=IN_REVIEW'))
  })

  it('says only administrators can manage guidance when the server refuses', async () => {
    vi.stubGlobal('fetch', async () => json(403, { code: 'FORBIDDEN' }))
    renderAt('/admin/guidance')

    expect(await screen.findByText('Only administrators can manage guidance')).toBeInTheDocument()
  })
})

describe('New guidance article', () => {
  it('checks the form before sending it', async () => {
    renderAt('/admin/guidance/new')
    await screen.findByRole('option', { name: 'Beans' })

    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByText('Enter a title.')).toBeInTheDocument()
    expect(screen.getByText('Enter the steps.')).toBeInTheDocument()
    expect(screen.getByText('Choose a topic.')).toBeInTheDocument()
    expect(changes()).toEqual([])
  })

  it('saves a draft without a source yet, and opens it', async () => {
    const router = renderAt('/admin/guidance/new')
    await screen.findByRole('option', { name: 'Beans' })

    await userEvent.selectOptions(screen.getByLabelText('Topic'), 'IRRIGATION')
    await userEvent.type(screen.getByLabelText('Title'), '  Test watering guide ')
    await userEvent.type(screen.getByLabelText('Steps'), 'Test step one.{enter}Test step two.')
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/admin/guidance/9'))
    expect(changes()).toEqual(['POST '])
    expect(lastBody()).toEqual({
      articleType: 'GUIDE',
      cropId: null,
      cropStage: null,
      topic: 'IRRIGATION',
      language: 'SI',
      title: 'Test watering guide',
      body: 'Test step one.\nTest step two.',
      sourceName: null,
      sourceUrl: null,
      sourcePublishedOn: null,
      districtIds: [],
      officerAdvised: false,
    })
  })

  it('tags the districts the advice is for (ATC-043)', async () => {
    renderAt('/admin/guidance/new')
    await userEvent.click(await screen.findByLabelText('Matale'))
    await userEvent.click(screen.getByLabelText('Kandy'))

    await userEvent.selectOptions(screen.getByLabelText('Topic'), 'PLANTING')
    await userEvent.type(screen.getByLabelText('Title'), 'Test hill guide')
    await userEvent.type(screen.getByLabelText('Steps'), 'Test step one.')
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(changes()).toEqual(['POST ']))
    // In the order of the list, whatever order they were ticked in
    expect(lastBody()).toMatchObject({ districtIds: [4, 5] })
  })

  it('saves the contact-officer tick, and needs none for a high-risk topic (ATC-044)', async () => {
    renderAt('/admin/guidance/new')
    await screen.findByRole('option', { name: 'Beans' })
    const tick = 'Tell farmers to contact an officer'
    const always = 'Farmers are always told to contact an officer for this topic.'

    await userEvent.selectOptions(screen.getByLabelText('Topic'), 'PEST_DISEASE')
    expect(await screen.findByText(always)).toBeInTheDocument()
    expect(screen.queryByLabelText(tick)).not.toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Topic'), 'FERTILIZER')
    await userEvent.click(await screen.findByLabelText(tick))
    expect(screen.queryByText(always)).not.toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Title'), 'Test fertilizer guide')
    await userEvent.type(screen.getByLabelText('Steps'), 'Test step one.')
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(changes()).toEqual(['POST ']))
    expect(lastBody()).toMatchObject({ topic: 'FERTILIZER', officerAdvised: true })
  })

  it('refuses a source link that is not a web address', async () => {
    renderAt('/admin/guidance/new')
    await screen.findByRole('option', { name: 'Beans' })

    await userEvent.type(screen.getByLabelText('Link to the original (optional)'), 'javascript:x')
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(
      await screen.findByText('Enter a link that starts with http:// or https://.'),
    ).toBeInTheDocument()
  })
})

describe('Reviewing an article', () => {
  it('needs the source before a draft is sent for review', async () => {
    saved = { ...draft, sourceName: undefined }
    renderAt('/admin/guidance/5')

    expect(await screen.findByText(/Add the source and save the draft/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Send for review' })).toBeDisabled()
  })

  it('sends a draft for review, then publishes it', async () => {
    renderAt('/admin/guidance/5')

    await userEvent.click(await screen.findByRole('button', { name: 'Send for review' }))
    expect(
      await screen.findByText('A reviewer can now publish it or send it back.'),
    ).toBeInTheDocument()

    // In review: the steps are shown as farmers will see them
    const preview = screen.getByRole('list', { name: 'Steps' })
    expect(
      within(preview)
        .getAllByRole('listitem')
        .map((step) => step.textContent),
    ).toEqual(['Test step one.', 'Test step two.'])
    await userEvent.click(screen.getByRole('button', { name: 'Publish' }))

    expect(await screen.findByText('Farmers can now see this guidance.')).toBeInTheDocument()
    expect(changes()).toEqual(['POST /5/submit', 'POST /5/publish'])
  })

  it('sends an article back with what to fix', async () => {
    saved = { ...draft, status: 'IN_REVIEW' }
    renderAt('/admin/guidance/5')

    await userEvent.click(await screen.findByRole('button', { name: 'Send back to draft' }))
    expect(await screen.findByText('Enter a reason.')).toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('What should be fixed?'), 'Add the source date.')
    await userEvent.click(screen.getByRole('button', { name: 'Send back to draft' }))

    expect(await screen.findByText('Sent back by the reviewer')).toBeInTheDocument()
    expect(screen.getByText('Add the source date.')).toBeInTheDocument()
    expect(lastBody()).toEqual({ reason: 'Add the source date.' })
  })

  it('shows what to do when a step is refused', async () => {
    saved = { ...draft, status: 'IN_REVIEW' }
    forced = json(409, {
      code: 'CONFLICT',
      detail: 'Add the source before publishing this article.',
    })
    renderAt('/admin/guidance/5')

    await userEvent.click(await screen.findByRole('button', { name: 'Publish' }))

    expect(await screen.findByText('This step cannot be done now')).toBeInTheDocument()
    expect(screen.getByText('Add the source before publishing this article.')).toBeInTheDocument()
  })
})

describe('Published guidance', () => {
  const published: AdminGuidanceArticle = {
    ...draft,
    status: 'PUBLISHED',
    reviewedBy: 7,
    reviewedAt: '2026-12-02T03:00:00Z',
    publishedAt: '2026-12-02T03:00:00Z',
  }

  it('shows the districts it is for, and keeps them ticked', async () => {
    saved = { ...published, districtIds: [5] }
    renderAt('/admin/guidance/5')

    expect(await screen.findByText('Area: Matale')).toBeInTheDocument()
    expect(await screen.findByLabelText('Matale')).toBeChecked()
    expect(screen.getByLabelText('Kandy')).not.toBeChecked()
  })

  it('keeps its crop when the crop was deactivated (ATC-098)', async () => {
    saved = { ...published, crop: { id: 8, nameEn: 'Test crop' } }
    renderAt('/admin/guidance/5')

    expect(await screen.findByLabelText('Crop')).toHaveDisplayValue('Test crop')
    await userEvent.type(screen.getByLabelText('Why are you correcting it?'), 'Fixed a typo.')
    await userEvent.click(screen.getByRole('button', { name: 'Save correction' }))

    await waitFor(() => expect(changes()).toEqual(['POST /5/correct']))
    expect(lastBody()).toMatchObject({ cropId: 8 })
  })

  it('is corrected with a reason, without changing its language', async () => {
    saved = published
    renderAt('/admin/guidance/5')

    const title = await screen.findByLabelText('Title')
    expect(screen.getByLabelText('Language of the text')).toBeDisabled()
    await userEvent.clear(title)
    await userEvent.type(title, 'Test planting guide, corrected')
    await userEvent.click(screen.getByRole('button', { name: 'Save correction' }))
    expect(await screen.findByText('Enter a reason.')).toBeInTheDocument()
    expect(changes()).toEqual([])

    await userEvent.type(screen.getByLabelText('Why are you correcting it?'), 'Fixed a typo.')
    await userEvent.click(screen.getByRole('button', { name: 'Save correction' }))

    expect(await screen.findByText('Correction saved')).toBeInTheDocument()
    expect(changes()).toEqual(['POST /5/correct'])
    expect(lastBody()).toMatchObject({
      title: 'Test planting guide, corrected',
      reason: 'Fixed a typo.',
    })
    expect(lastBody()).not.toHaveProperty('language')
  })

  it('keeps the contact-officer tick when corrected, and previews the advice (ATC-044)', async () => {
    saved = { ...published, officerAdvised: true }
    renderAt('/admin/guidance/5')

    expect(await screen.findByText('Contact an agricultural officer')).toBeInTheDocument()
    expect(screen.getByLabelText('Tell farmers to contact an officer')).toBeChecked()
    await userEvent.type(screen.getByLabelText('Why are you correcting it?'), 'Fixed a typo.')
    await userEvent.click(screen.getByRole('button', { name: 'Save correction' }))

    await waitFor(() => expect(changes()).toEqual(['POST /5/correct']))
    expect(lastBody()).toMatchObject({ officerAdvised: true })
  })

  it('previews the advice for a high-risk topic that nobody ticked (ATC-044)', async () => {
    saved = { ...published, topic: 'PEST_DISEASE', officerAdvised: false }
    renderAt('/admin/guidance/5')

    expect(await screen.findByText('Contact an agricultural officer')).toBeInTheDocument()
  })

  it('is archived with a reason', async () => {
    saved = published
    renderAt('/admin/guidance/5')

    await userEvent.type(await screen.findByLabelText('Why is it archived?'), 'Out of date.')
    await userEvent.click(screen.getByRole('button', { name: 'Archive' }))

    expect(await screen.findByText('Farmers no longer see this guidance.')).toBeInTheDocument()
    expect(changes()).toEqual(['POST /5/archive'])
    expect(lastBody()).toEqual({ reason: 'Out of date.' })
  })

  it('marks a field the server did not accept', async () => {
    saved = { ...draft, status: 'IN_REVIEW' }
    forced = json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'cropId' }] })
    renderAt('/admin/guidance/5')

    await userEvent.click(await screen.findByRole('button', { name: 'Save changes' }))

    expect(
      await screen.findByText('Check this field: the server did not accept it.'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('Crop')).toHaveAttribute('aria-invalid', 'true')
  })
})

describe('Language versions (ATC-046)', () => {
  const english = { id: 5, language: 'EN', status: 'PUBLISHED' } as const
  const sinhala = { id: 6, language: 'SI', status: 'PUBLISHED' } as const
  const published: AdminGuidanceArticle = { ...draft, status: 'PUBLISHED', versions: [english] }
  const tick = 'A fluent Sinhala speaker checked the safety wording'
  const conflict = () => json(409, { code: 'CONFLICT', detail: 'Server sentence.' })
  const needsCheck = () =>
    json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'safetyWordingChecked' }] })

  async function typeTranslation() {
    await userEvent.click(await screen.findByRole('button', { name: 'Add Sinhala version' }))
    await userEvent.type(screen.getByLabelText('Title in Sinhala'), 'පරීක්ෂණ මාතෘකාව')
    await userEvent.type(screen.getByLabelText('Steps in Sinhala'), 'පියවර එක')
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
  }

  async function saveCorrection() {
    await userEvent.type(screen.getByLabelText('Why are you correcting it?'), 'Test reason.')
    await userEvent.click(screen.getByRole('button', { name: 'Save correction' }))
  }

  it('adds the Sinhala version next to the original text, and opens the new draft', async () => {
    saved = published
    const router = renderAt('/admin/guidance/5')

    await userEvent.click(await screen.findByRole('button', { name: 'Add Sinhala version' }))
    const original = screen.getByRole('region', { name: 'Original text' })
    expect(original).toHaveTextContent('Test planting guide')
    expect(original).toHaveTextContent('Test step two.')
    await userEvent.click(screen.getByRole('button', { name: 'Save draft' }))
    expect(await screen.findByText('Enter a title.')).toBeInTheDocument()
    expect(changes()).toEqual([])

    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    await typeTranslation()

    await waitFor(() => expect(router.state.location.pathname).toBe('/admin/guidance/9'))
    expect(changes()).toEqual(['POST /5/translations'])
    expect(lastBody()).toEqual({ language: 'SI', title: 'පරීක්ෂණ මාතෘකාව', body: 'පියවර එක' })
  })

  it('links to the other versions, and offers only a missing language', async () => {
    saved = { ...published, versions: [english, sinhala] }
    renderAt('/admin/guidance/5')

    const versions = await screen.findByRole('list', { name: 'Languages' })
    expect(within(versions).getByRole('link', { name: 'Sinhala' })).toHaveAttribute(
      'href',
      '/admin/guidance/6',
    )
    expect(versions).toHaveTextContent('English (this one)')
    expect(screen.queryByRole('button', { name: /^Add .* version$/ })).not.toBeInTheDocument()
  })

  it('keeps the typed text when another admin added the language first', async () => {
    saved = published
    renderAt('/admin/guidance/5')
    await screen.findByRole('button', { name: 'Add Sinhala version' })
    saved = { ...published, versions: [english, { ...sinhala, status: 'DRAFT' }] }
    forced = conflict()
    await typeTranslation()

    expect(
      await screen.findByText(/The Sinhala version of this article already exists/),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open the Sinhala version' })).toHaveAttribute(
      'href',
      '/admin/guidance/6',
    )
    expect(screen.getByLabelText('Steps in Sinhala')).toHaveValue('පියවර එක')
  })

  it('marks a translation field the server did not accept', async () => {
    saved = published
    forced = json(400, { code: 'VALIDATION_FAILED', errors: [{ field: 'title' }] })
    renderAt('/admin/guidance/5')
    await typeTranslation()

    await waitFor(() =>
      expect(screen.getByLabelText('Title in Sinhala')).toHaveAttribute('aria-invalid', 'true'),
    )
  })

  it('publishes a Sinhala safety article only after the wording is confirmed', async () => {
    saved = { ...draft, language: 'SI', status: 'IN_REVIEW', safetyCheckNeeded: true }
    renderAt('/admin/guidance/5')

    const publish = await screen.findByRole('button', { name: 'Publish' })
    expect(publish).toBeDisabled()
    await userEvent.click(screen.getByLabelText(tick))
    await userEvent.click(publish)

    expect(await screen.findByText('Farmers can now see this guidance.')).toBeInTheDocument()
    expect(lastBody()).toEqual({ safetyWordingChecked: true })
  })

  it('asks for the check when only the server knows that publishing needs it', async () => {
    saved = { ...draft, language: 'SI', status: 'IN_REVIEW', safetyCheckNeeded: false }
    forced = needsCheck()
    renderAt('/admin/guidance/5')

    const publish = await screen.findByRole('button', { name: 'Publish' })
    expect(screen.queryByLabelText(tick)).not.toBeInTheDocument()
    await userEvent.click(publish)

    expect(await screen.findByText(/then tick the box/)).toBeInTheDocument()
    await userEvent.click(await screen.findByLabelText(tick))
    await userEvent.click(screen.getByRole('button', { name: 'Publish' }))
    expect(await screen.findByText('Farmers can now see this guidance.')).toBeInTheDocument()
  })

  it('needs the check when the words of a Sinhala safety article are corrected', async () => {
    saved = {
      ...published,
      language: 'SI',
      officerAdvised: true,
      safetyCheckNeeded: true,
      safetyCheckedAt: '2026-12-02T03:00:00Z',
    }
    renderAt('/admin/guidance/5')

    const title = await screen.findByLabelText('Title')
    // The saved words were checked already
    expect(screen.queryByLabelText(tick)).not.toBeInTheDocument()
    await userEvent.type(title, ' 2')
    expect(await screen.findByLabelText(tick)).toBeInTheDocument()
    await saveCorrection()
    expect(await screen.findByText(/then tick the box/)).toBeInTheDocument()
    expect(changes()).toEqual([])

    await userEvent.click(screen.getByLabelText(tick))
    await userEvent.click(screen.getByRole('button', { name: 'Save correction' }))
    await waitFor(() => expect(changes()).toEqual(['POST /5/correct']))
    expect(lastBody()).toMatchObject({ safetyWordingChecked: true })
  })

  it('needs the check when an English correction makes the Sinhala version a safety article', async () => {
    saved = { ...published, versions: [english, sinhala] }
    renderAt('/admin/guidance/5')

    const officer = await screen.findByLabelText('Tell farmers to contact an officer')
    expect(screen.queryByLabelText(tick)).not.toBeInTheDocument()
    await userEvent.click(officer)
    await userEvent.click(await screen.findByLabelText(tick))
    // Not a safety article after all: the tick goes away and is not sent
    await userEvent.click(officer)
    expect(screen.queryByLabelText(tick)).not.toBeInTheDocument()
    await saveCorrection()

    await waitFor(() => expect(changes()).toEqual(['POST /5/correct']))
    expect(lastBody()).toMatchObject({ officerAdvised: false, safetyWordingChecked: null })
  })

  it('asks for the check when only the server knows that a correction needs it', async () => {
    saved = published
    forced = needsCheck()
    renderAt('/admin/guidance/5')
    await screen.findByLabelText('Title')
    await saveCorrection()

    expect(await screen.findByLabelText(tick)).toHaveAttribute('aria-invalid', 'true')
  })

  it('explains that a draft cannot change tags shared with a published version', async () => {
    saved = { ...draft, versions: [{ ...english, status: 'DRAFT' }, sinhala] }
    forced = conflict()
    renderAt('/admin/guidance/5')

    await userEvent.selectOptions(await screen.findByLabelText('Topic'), 'IRRIGATION')
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByText(/This article is published in Sinhala/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open the Sinhala version' })).toHaveAttribute(
      'href',
      '/admin/guidance/6',
    )
    expect(screen.queryByText('Server sentence.')).not.toBeInTheDocument()
  })
})
