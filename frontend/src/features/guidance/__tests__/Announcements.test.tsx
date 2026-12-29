import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { REFRESH_URL } from '../../../api/client'
import i18n from '../../../i18n'
import { usePreferencesStore } from '../../../stores/preferences'
import type { AdminAnnouncement } from '../api/announcements'
import { AdminAnnouncementsPage } from '../pages/AdminAnnouncementsPage'
import { AnnouncementsPage } from '../pages/AnnouncementsPage'

// Made-up announcements
const shown: AdminAnnouncement = {
  id: 1,
  titleEn: 'Test soil day',
  titleSi: 'පරීක්ෂණ පස් දිනය',
  textEn: 'Bring a bag of soil.\n<b>Free</b>',
  textSi: 'පස් මල්ලක් ගෙනෙන්න.',
  role: 'FARMER',
  districtIds: [4, 7],
  startsOn: '2026-12-20',
  endsOn: '2027-01-05',
  state: 'SHOWN',
  endedAt: null,
  version: 3,
}
const over: AdminAnnouncement = { ...shown, id: 2, titleEn: 'Old news', state: 'OVER' }

type Sent = { method: string; path: string; body: Record<string, unknown> }
let sent: Sent[]
let mine: () => Response
let answer: () => Response
let adminStatus: number
let districtsStatus: number

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

beforeEach(() => {
  sent = []
  mine = () => json(200, [shown])
  answer = () => json(200, shown)
  adminStatus = 200
  districtsStatus = 200
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    // No session to renew: a 401 means signed out
    if (String(path) === REFRESH_URL) return json(401, { status: 401 })
    const method = init?.method ?? 'GET'
    if (path === '/api/shared/districts') {
      if (districtsStatus !== 200) return json(districtsStatus, { status: districtsStatus })
      return json(200, [
        { id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' },
        { id: 7, nameEn: 'Galle', nameSi: 'ගාල්ල' },
      ])
    }
    if (path === '/api/guidance/announcements') return mine()
    if (method === 'GET') {
      return json(adminStatus, {
        items: [shown, over],
        page: 0,
        size: 20,
        totalItems: 2,
        totalPages: 1,
      })
    }
    sent.push({ method, path, body: JSON.parse(String(init?.body)) as Sent['body'] })
    return answer()
  })
  // Fri 25 Dec, 01:00 in Sri Lanka, still 24 Dec in UTC. Only Date is faked, so timers still run.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-24T19:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  act(() => usePreferencesStore.setState({ language: 'en' }))
})

function renderPage(page: ReactNode) {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter>{page}</MemoryRouter>
    </QueryClientProvider>,
  )
}

const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } })

/** The new announcement form, with everything but the audience filled in */
async function fillForm() {
  renderPage(<AdminAnnouncementsPage />)
  await screen.findByLabelText('Title in English')
  type('Title in English', 'Test news')
  type('Title in Sinhala', 'පරීක්ෂණ පුවත')
  type('Text in English', 'Test text.')
  type('Text in Sinhala', 'පරීක්ෂණ පෙළ.')
  type('First day', '2026-12-25')
  type('Last day', '2026-12-31')
}
const publish = () => userEvent.click(screen.getByRole('button', { name: 'Publish' }))

/** One announcement in the admin list */
const row = async (title: string) =>
  within((await screen.findByText(title)).closest('li') as HTMLElement)

describe('Announcements for a user (ATC-095)', () => {
  it('shows the text as plain text, who it is for, and the last day', async () => {
    renderPage(<AnnouncementsPage />)

    expect(await screen.findByRole('heading', { name: 'Test soil day' })).toBeInTheDocument()
    // HTML in the text is shown, never used
    expect(screen.getByText(/<b>Free<\/b>/)).toBeInTheDocument()
    expect(
      await screen.findByText('For: Farmers in Kandy, Galle. Shown until Tue 5 Jan 2027.'),
    ).toBeInTheDocument()
  })

  it('never calls a district deactivated before the districts are loaded, and can try again', async () => {
    districtsStatus = 500
    renderPage(<AnnouncementsPage />)

    expect(await screen.findByText(/^For: Farmers in 2 districts\./)).toBeInTheDocument()
    expect(screen.queryByText(/deactivated/)).not.toBeInTheDocument()

    districtsStatus = 200
    await userEvent.click(await screen.findByRole('button', { name: 'Try again' }))
    expect(await screen.findByText(/^For: Farmers in Kandy, Galle\./)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
  })

  it('is in Sinhala, and says when there is no Tamil yet', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderPage(<AnnouncementsPage />)
    expect(await screen.findByText('පස් මල්ලක් ගෙනෙන්න.')).toHaveAttribute('lang', 'si')

    await act(() => i18n.changeLanguage('ta'))
    expect(screen.getByText('Not yet available in Tamil')).toBeInTheDocument()
    expect(screen.getByText(/Bring a bag of soil/)).toHaveAttribute('lang', 'en')
  })

  it.each([
    [() => json(200, []), 'No announcements now'],
    [() => json(500, { status: 500 }), 'The announcements could not be loaded'],
    [() => json(401, { status: 401 }), 'Sign in to see announcements'],
  ])('says why there is nothing (%#)', async (response, text) => {
    mine = response
    renderPage(<AnnouncementsPage />)

    expect(await screen.findByText(text)).toBeInTheDocument()
  })
})

describe('Announcements for administrators (ATC-095)', () => {
  it('says who will see it before it is published, and sends it', async () => {
    await fillForm()
    expect(screen.getByText('Who will see it: Everyone')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Who is it for?'), 'Farmers')
    await userEvent.click(screen.getByRole('checkbox', { name: 'Kandy' }))
    expect(screen.getByText('Who will see it: Farmers in Kandy')).toBeInTheDocument()
    await publish()

    expect(await screen.findByText(/The announcement is saved/)).toBeInTheDocument()
    expect(sent).toEqual([
      {
        method: 'POST',
        path: '/api/admin/announcements',
        body: {
          titleEn: 'Test news',
          titleSi: 'පරීක්ෂණ පුවත',
          textEn: 'Test text.',
          textSi: 'පරීක්ෂණ පෙළ.',
          role: 'FARMER',
          districtIds: [4],
          startsOn: '2026-12-25',
          endsOn: '2026-12-31',
        },
      },
    ])
    expect(screen.getByLabelText('Title in English')).toHaveValue('')
  })

  it('is for every district after "Every district"', async () => {
    await fillForm()
    await userEvent.click(screen.getByRole('checkbox', { name: 'Galle' }))
    await userEvent.click(screen.getByRole('button', { name: 'Every district' }))
    await publish()

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0].body).toMatchObject({ role: null, districtIds: [] })
  })

  it.each([
    // 24 Dec is over in Sri Lanka
    ['First day', '2026-12-24', 'Choose today or a later day.'],
    ['Last day', '2026-12-24', 'The last day cannot be before the first day.'],
    ['Last day', '2027-12-26', 'The last day can be at most one year after the first day.'],
    ['Title in Sinhala', ' ', 'Enter the title.'],
  ])('refuses %s "%s"', async (label, value, text) => {
    await fillForm()
    type(label, value)
    await publish()

    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(sent).toHaveLength(0)
  })

  it('corrects one with a reason and the version that was opened', async () => {
    renderPage(<AdminAnnouncementsPage />)
    const news = await row('Test soil day')
    expect(news.getByText('Shown now')).toBeInTheDocument()
    await userEvent.click(news.getByRole('button', { name: 'Correct' }))
    fireEvent.change(news.getByLabelText('Title in English'), { target: { value: 'New title' } })
    await userEvent.click(news.getByRole('button', { name: 'Save correction' }))
    expect(await news.findByText('Enter a reason.')).toBeInTheDocument()

    answer = () => json(409, { status: 409, code: 'CONFLICT', detail: 'Changed in the meantime.' })
    await userEvent.type(news.getByLabelText('Why is it corrected?'), 'Wrong title')
    await userEvent.click(news.getByRole('button', { name: 'Save correction' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toMatchObject({
      method: 'PUT',
      path: '/api/admin/announcements/1',
      // The past first day may stay
      body: { titleEn: 'New title', startsOn: '2026-12-20', version: 3, reason: 'Wrong title' },
    })
    // The form stays open, so nothing that was typed is lost
    expect(await news.findByRole('alert')).toBeInTheDocument()
    expect(news.getByLabelText('Title in English')).toHaveValue('New title')
  })

  it('ends one with a reason; one that is over cannot be changed', async () => {
    renderPage(<AdminAnnouncementsPage />)
    expect((await row('Old news')).queryByRole('button')).not.toBeInTheDocument()

    const news = await row('Test soil day')
    await userEvent.click(news.getByRole('button', { name: 'End now' }))
    await userEvent.type(news.getByLabelText('Why is it ended?'), 'Cancelled')
    await userEvent.click(news.getByRole('button', { name: 'End now' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toEqual({
      method: 'POST',
      path: '/api/admin/announcements/1/end',
      body: { reason: 'Cancelled' },
    })
  })

  it('tells everybody else that it is for administrators', async () => {
    adminStatus = 403
    renderPage(<AdminAnnouncementsPage />)

    expect(
      await screen.findByText('Only administrators can manage announcements'),
    ).toBeInTheDocument()
    expect(screen.queryByLabelText('Title in English')).not.toBeInTheDocument()
  })
})
