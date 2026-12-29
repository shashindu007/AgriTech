import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { comeBack } from '../../../test/comeBack'
import type { GuidanceArticle, GuidanceList, GuidanceSummary } from '../api/queries'
import { readGuidanceFilters } from '../hooks/useGuidanceFilters'
import { guidanceRoutes } from '../routes'

// Made-up crops and test text only, never real farming advice (docs/rules/README.md)
const planting: GuidanceSummary = {
  id: 11,
  articleType: 'GUIDE',
  crop: { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' },
  cropStage: 'PLANTING',
  topic: 'PLANTING',
  language: 'EN',
  title: 'Test planting guide',
  source: { name: 'Test source', url: 'https://example.org/test', publishedOn: '2026-10-01' },
  publishedAt: '2026-11-01T02:30:00Z',
}

const article: GuidanceArticle = {
  ...planting,
  body: 'Test step one.\n\nTest step two.\n',
  languages: ['EN'],
}

const kandy = { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' }
const matale = { id: 5, nameEn: 'Matale', nameSi: 'මාතලේ' }
const galle = { id: 7, nameEn: 'Galle', nameSi: 'ගාල්ල' }
const matara = { id: 8, nameEn: 'Matara', nameSi: 'මාතර' }

function list(items: GuidanceSummary[], extra: Partial<GuidanceList> = {}): GuidanceList {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: 1, ...extra }
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

/** Answers the list and article requests; the crop list is answered separately. */
let fetchMock: Mock

beforeEach(() => {
  fetchMock = vi.fn()
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) =>
    String(path).endsWith('/filter-options')
      ? json(200, {
          crops: [{ id: 3, nameEn: 'Beans', nameSi: 'බෝංචි' }],
          districts: [kandy, matale],
        })
      : (fetchMock(path, init) as Promise<Response>),
  )
  vi.stubGlobal('scrollTo', vi.fn())
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 7, 9, 0))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/guidance', children: guidanceRoutes }], {
    initialEntries: [path],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

const requested = (call: number) => String(fetchMock.mock.calls[call][0])

describe('Guidance list', () => {
  it('lists published guidance with its topic, stage, crop, source and date', async () => {
    fetchMock.mockResolvedValue(json(200, list([planting])))
    usePreferencesStore.setState({ language: 'en' })
    renderAt('/guidance')

    const link = await screen.findByRole('link', { name: /Test planting guide/ })
    expect(link).toHaveAttribute('href', '/guidance/11')
    expect(link).toHaveTextContent('Planting')
    expect(link).toHaveTextContent('Beans')
    expect(link).toHaveTextContent('Source: Test source')
    expect(link).toHaveTextContent('Published Sun 1 Nov')
    // Not changed since it was published, so no update date
    expect(link).not.toHaveTextContent('Updated')
    // The screen is in English, so no "In English" label
    expect(link).not.toHaveTextContent('In English')
    expect(requested(0)).toContain('language=EN')
  })

  it('shows the update date of an article corrected after publishing, as a Sri Lanka day', async () => {
    // 20:00 UTC on 20 Nov is already 21 Nov in Sri Lanka
    fetchMock.mockResolvedValue(
      json(200, list([{ ...planting, updatedAt: '2026-11-20T20:00:00Z' }])),
    )
    usePreferencesStore.setState({ language: 'en' })
    renderAt('/guidance')

    const link = await screen.findByRole('link', { name: /Test planting guide/ })
    expect(link).toHaveTextContent('Published Sun 1 Nov · Updated Sat 21 Nov')
  })

  it('says when an article is not in the screen language', async () => {
    fetchMock.mockResolvedValue(json(200, list([planting])))
    usePreferencesStore.setState({ language: 'si' })
    renderAt('/guidance')

    const link = await screen.findByRole('link', { name: /Test planting guide/ })
    expect(link).toHaveTextContent('ඉංග්‍රීසියෙන්')
    expect(link).toHaveTextContent('බෝංචි')
    expect(requested(0)).toContain('language=SI')
  })

  it('names the real language of an article the server fell back to', async () => {
    // Only in Sinhala, and the screen is in English: the server falls back EN, SI, then TA
    const sinhalaOnly: GuidanceSummary = { ...planting, language: 'SI', title: 'පරීක්ෂණ මාතෘකාව' }
    fetchMock.mockResolvedValue(json(200, list([sinhalaOnly])))
    usePreferencesStore.setState({ language: 'en' })
    renderAt('/guidance')

    const link = await screen.findByRole('link', { name: /පරීක්ෂණ මාතෘකාව/ })
    expect(link).toHaveTextContent('In Sinhala')
    expect(link).not.toHaveTextContent('In English')
  })

  it('shows every language of an article, each in its own name (ATC-046)', async () => {
    fetchMock.mockResolvedValue(json(200, list([{ ...planting, languages: ['EN', 'SI'] }])))
    usePreferencesStore.setState({ language: 'en' })
    renderAt('/guidance')

    const link = await screen.findByRole('link', { name: /Test planting guide/ })
    expect(link).toHaveTextContent('සිංහල · English')
    expect(within(link).getByText('සිංහල')).toHaveAttribute('lang', 'si')
  })

  it('filters by topic chip, crop and stage, and keeps them in the address', async () => {
    fetchMock.mockResolvedValue(json(200, list([planting])))
    const user = userEvent.setup()
    const router = renderAt('/guidance')
    await screen.findByRole('link', { name: /Test planting guide/ })

    const topics = screen.getByRole('group', { name: 'Topic' })
    await user.click(within(topics).getByRole('button', { name: 'Irrigation' }))
    await waitFor(() =>
      expect(requested(fetchMock.mock.calls.length - 1)).toContain('topic=IRRIGATION'),
    )
    expect(within(topics).getByRole('button', { name: 'Irrigation' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    const crop = screen.getByLabelText('Crop')
    await waitFor(() => expect(crop).toBeEnabled())
    await user.selectOptions(crop, '3')
    await user.selectOptions(screen.getByLabelText('Crop stage'), 'FLOWERING')

    await waitFor(() => {
      const last = requested(fetchMock.mock.calls.length - 1)
      expect(last).toContain('cropId=3')
      expect(last).toContain('stage=FLOWERING')
      expect(last).toContain('topic=IRRIGATION')
    })
    expect(router.state.location.search).toContain('topic=IRRIGATION')
  })

  it('filters by district, and shows the districts an article is for (ATC-043)', async () => {
    fetchMock.mockResolvedValue(
      json(
        200,
        list([
          { ...planting, districts: [kandy, matale] },
          { ...planting, id: 12 },
        ]),
      ),
    )
    const user = userEvent.setup()
    renderAt('/guidance')

    const links = await screen.findAllByRole('link', { name: /Test planting guide/ })
    expect(links[0]).toHaveTextContent('Area: Kandy, Matale')
    // Not tagged for an area, so no area is claimed
    expect(links[1]).not.toHaveTextContent('Area:')

    const district = screen.getByLabelText('District')
    await waitFor(() => expect(district).toBeEnabled())
    await user.selectOptions(district, '4')

    await waitFor(() =>
      expect(requested(fetchMock.mock.calls.length - 1)).toContain('districtId=4'),
    )
  })

  it('keeps a tile short when an article is for many districts', async () => {
    fetchMock.mockResolvedValue(
      json(200, list([{ ...planting, districts: [kandy, matale, galle, matara] }])),
    )
    usePreferencesStore.setState({ language: 'si' })
    renderAt('/guidance')

    const link = await screen.findByRole('link', { name: /Test planting guide/ })
    expect(link).toHaveTextContent('ප්‍රදේශය: මහනුවර, මාතලේ, ගාල්ල තවත් 1')
  })

  it('tapping the selected topic again shows all topics', async () => {
    fetchMock.mockResolvedValue(json(200, list([planting])))
    const user = userEvent.setup()
    renderAt('/guidance?topic=PLANTING')
    await screen.findByRole('link', { name: /Test planting guide/ })

    await user.click(screen.getByRole('button', { name: 'Planting' }))

    await waitFor(() => expect(requested(fetchMock.mock.calls.length - 1)).not.toContain('topic='))
    expect(screen.getByRole('button', { name: 'All topics' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })

  it('says there is no guidance yet when nothing is published', async () => {
    fetchMock.mockResolvedValue(json(200, list([])))
    renderAt('/guidance')

    expect(await screen.findByText('No guidance yet')).toBeInTheDocument()
    expect(screen.getByText(/reviewed and published from approved sources/)).toBeInTheDocument()
  })

  it('offers to clear filters when nothing matches them', async () => {
    fetchMock.mockResolvedValue(json(200, list([])))
    const user = userEvent.setup()
    const router = renderAt('/guidance?topic=HARVEST')

    expect(await screen.findByText('No guidance matches these filters')).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: 'Clear filters' })[0])

    await waitFor(() => expect(router.state.location.search).toBe(''))
  })

  it('marks high-risk articles, and sends an unsure farmer to an officer (ATC-044)', async () => {
    fetchMock.mockResolvedValue(
      json(
        200,
        list([
          { ...planting, contactOfficer: false },
          { ...planting, id: 12, title: 'Test pest guide', contactOfficer: true },
        ]),
      ),
    )
    renderAt('/guidance')

    expect(await screen.findByRole('link', { name: /Test pest guide/ })).toHaveTextContent(
      'Contact an officer',
    )
    expect(screen.getByRole('link', { name: /Test planting guide/ })).not.toHaveTextContent(
      'Contact an officer',
    )
    expect(screen.getByText('Not sure what the problem is?')).toBeInTheDocument()
    expect(screen.getByText(/cannot diagnose crop problems/)).toBeInTheDocument()
  })

  it('still offers an officer when no article matches (ATC-044)', async () => {
    fetchMock.mockResolvedValue(json(200, list([])))
    renderAt('/guidance?topic=HARVEST')

    expect(await screen.findByText('No guidance matches these filters')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Call 1920/ })).toHaveAttribute('href', 'tel:1920')
  })

  it('asks a signed-out user to sign in, without a retry', async () => {
    fetchMock.mockResolvedValue(json(401, { status: 401, code: 'UNAUTHORIZED' }))
    renderAt('/guidance')

    expect(await screen.findByText('Sign in to see guidance')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('shows a retry when the list fails', async () => {
    fetchMock.mockResolvedValueOnce(json(500, { status: 500, code: 'INTERNAL_ERROR' }))
    renderAt('/guidance')

    expect(await screen.findByText('Guidance could not be loaded')).toBeInTheDocument()
    fetchMock.mockResolvedValueOnce(json(200, list([planting])))
    await userEvent.setup().click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('link', { name: /Test planting guide/ })).toBeInTheDocument()
  })

  it('shows the next page from the pager', async () => {
    fetchMock.mockResolvedValue(json(200, list([planting], { totalItems: 25, totalPages: 2 })))
    const user = userEvent.setup()
    renderAt('/guidance')
    await screen.findByRole('link', { name: /Test planting guide/ })

    await user.click(screen.getByRole('button', { name: 'Next' }))

    await waitFor(() => expect(requested(fetchMock.mock.calls.length - 1)).toContain('page=1'))
  })
})

describe('Guidance article', () => {
  it('shows the steps, the source and both dates', async () => {
    fetchMock.mockResolvedValue(json(200, article))
    renderAt('/guidance/11')

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Test planting guide' }),
    ).toBeInTheDocument()
    const steps = within(screen.getByRole('list', { name: 'Steps' })).getAllByRole('listitem')
    // Empty lines are not steps
    expect(steps.map((step) => step.textContent)).toEqual(['1Test step one.', '2Test step two.'])
    expect(screen.getByText('Test source')).toBeInTheDocument()
    expect(screen.getByText('Thu 1 Oct')).toBeInTheDocument()
    expect(screen.getByText('Sun 1 Nov')).toBeInTheDocument()
    expect(
      screen.getByText(/Checked by an authorised officer or administrator/),
    ).toBeInTheDocument()
    // Not changed since it was published, so no update row
    expect(screen.queryByText('Updated in AgriTech Connect')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open the original on example.org' })).toHaveAttribute(
      'href',
      'https://example.org/test',
    )
    expect(requested(0)).toBe('/api/guidance/articles/11')
  })

  it('tells the farmer to contact an officer before the steps, never a diagnosis (ATC-044)', async () => {
    fetchMock.mockResolvedValue(json(200, { ...article, contactOfficer: true }))
    renderAt('/guidance/11')

    const advice = await screen.findByText('Contact an agricultural officer')
    expect(screen.getByText(/It is not a diagnosis of your crop/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Call 1920/ })).toHaveAttribute('href', 'tel:1920')
    expect(
      advice.compareDocumentPosition(screen.getByRole('list', { name: 'Steps' })) &
        Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy()
  })

  it('does not ask for an officer on an ordinary article (ATC-044)', async () => {
    fetchMock.mockResolvedValue(json(200, { ...article, contactOfficer: false }))
    renderAt('/guidance/11')

    await screen.findByRole('list', { name: 'Steps' })
    expect(screen.queryByText('Contact an agricultural officer')).not.toBeInTheDocument()
  })

  it('shows the update date of an article corrected after publishing', async () => {
    fetchMock.mockResolvedValue(json(200, { ...article, updatedAt: '2026-11-20T05:00:00Z' }))
    renderAt('/guidance/11')

    const updated = await screen.findByText('Updated in AgriTech Connect')
    expect(updated.nextElementSibling).toHaveTextContent('Fri 20 Nov')
    // The first publish date is still shown
    expect(screen.getByText('Published in AgriTech Connect').nextElementSibling).toHaveTextContent(
      'Sun 1 Nov',
    )
  })

  it('says when the source gave no date, and offers no link without one', async () => {
    fetchMock.mockResolvedValue(json(200, { ...article, source: { name: 'Test source' } }))
    renderAt('/guidance/11')

    const sourceDate = await screen.findByText('Source date')
    expect(sourceDate.nextElementSibling).toHaveTextContent('Not given by the source')
    expect(screen.queryByRole('link', { name: /Open the original/ })).not.toBeInTheDocument()
  })

  it('labels English text on a Sinhala screen', async () => {
    usePreferencesStore.setState({ language: 'si' })
    fetchMock.mockResolvedValue(json(200, article))
    renderAt('/guidance/11')

    expect(await screen.findByText('ඉංග්‍රීසියෙන් පමණක් ලබා ගත හැක')).toBeInTheDocument()
  })

  it('names the real language of an article page the server fell back to', async () => {
    usePreferencesStore.setState({ language: 'en' })
    fetchMock.mockResolvedValue(json(200, { ...article, language: 'SI', languages: ['SI'] }))
    renderAt('/guidance/11')

    expect(await screen.findByText('Available in Sinhala only')).toBeInTheDocument()
    expect(screen.queryByText('Available in English only')).not.toBeInTheDocument()
  })

  it('opens the version in the other language (ATC-046)', async () => {
    usePreferencesStore.setState({ language: 'en' })
    const versions: GuidanceArticle['versions'] = [
      { id: 11, language: 'EN' },
      { id: 12, language: 'SI' },
    ]
    fetchMock.mockImplementation(async (path: string) =>
      path.endsWith('/12')
        ? json(200, { ...article, id: 12, language: 'SI', title: 'පරීක්ෂණ මාතෘකාව', versions })
        : json(200, { ...article, versions }),
    )
    const router = renderAt('/guidance/11')

    await userEvent.click(await screen.findByRole('button', { name: 'සිංහලෙන් කියවන්න' }))

    expect(await screen.findByRole('heading', { name: 'පරීක්ෂණ මාතෘකාව' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/guidance/12')
    expect(screen.getByRole('button', { name: 'Read in English' })).toBeInTheDocument()
    // It can be read in English, so "Sinhala only" would be wrong
    expect(screen.queryByText('Available in Sinhala only')).not.toBeInTheDocument()
  })

  it('offers no other language when only one is published (ATC-046)', async () => {
    fetchMock.mockResolvedValue(json(200, { ...article, versions: [{ id: 11, language: 'EN' }] }))
    renderAt('/guidance/11')

    await screen.findByRole('list', { name: 'Steps' })
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('says when an article is not found', async () => {
    fetchMock.mockResolvedValue(json(404, { status: 404, code: 'NOT_FOUND' }))
    renderAt('/guidance/99')

    expect(await screen.findByText('Guidance not found')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to guidance' })).toHaveAttribute(
      'href',
      '/guidance',
    )
  })

  it('does not ask the server for an address that is not an ID', async () => {
    renderAt('/guidance/abc')

    expect(await screen.findByText('Guidance not found')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })
})

describe('readGuidanceFilters', () => {
  it('keeps valid filters and drops broken ones', () => {
    expect(
      readGuidanceFilters(
        new URLSearchParams('cropId=3&stage=FLOWERING&topic=HARVEST&districtId=4'),
      ),
    ).toEqual({
      cropId: 3,
      stage: 'FLOWERING',
      topic: 'HARVEST',
      districtId: 4,
    })
    expect(
      readGuidanceFilters(new URLSearchParams('cropId=0&stage=SOWING&topic=WEEDING&districtId=x')),
    ).toEqual({})
  })
})

describe('Guidance when a reload fails (ATC-103)', () => {
  it.each([
    ['list', '/guidance', list([planting])],
    ['article', '/guidance/11', article],
  ])('keeps the %s and says that it may be old', async (_page, path, answer) => {
    fetchMock.mockResolvedValueOnce(json(200, answer))
    usePreferencesStore.setState({ language: 'en' })
    renderAt(path)
    await screen.findByText('Test planting guide')

    fetchMock.mockResolvedValue(json(503, { code: 'SERVICE_UNAVAILABLE' }))
    vi.setSystemTime(new Date(2026, 11, 7, 11, 0))
    comeBack()

    expect(await screen.findByText('This may be out of date')).toBeInTheDocument()
    expect(screen.getByText('Test planting guide')).toBeInTheDocument()
  })
})
