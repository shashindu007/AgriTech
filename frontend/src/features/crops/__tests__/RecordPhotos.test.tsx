import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { CropCycle, RecordPhoto } from '../api/queries'
import { CropCycleCard } from '../components/CropCycleCard'

// Made-up crops and photos only (docs/rules/README.md)
const beans: CropCycle = {
  id: 21,
  plotName: 'North Field',
  cropId: 3,
  crop: { nameEn: 'Test beans' },
  plantingDate: '2020-12-01',
  expectedHarvestDate: '2021-03-01',
  currentStage: 'GROWING',
  status: 'ACTIVE',
}
const PHOTOS = '/api/crops/crop-cycles/21/photos'

const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status })

let photos: RecordPhoto[]
let photosStatus: number
let changes: { method: string; path: string; body: unknown }[]
/** The answers to an upload and to saving a photo */
let upload: () => Promise<Response>
let saved: () => Response

beforeEach(() => {
  photos = []
  photosStatus = 200
  changes = []
  upload = async () => json(201, { fileId: 50 })
  saved = () => json(201, { id: 9, fileId: 50 })
  // jsdom has no object URLs
  vi.stubGlobal(
    'URL',
    Object.assign(URL, { createObjectURL: () => 'blob:test', revokeObjectURL: () => undefined }),
  )
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const address = String(path)
    const method = init?.method ?? 'GET'
    if (method === 'POST' && address.startsWith('/api/shared/files')) return upload()
    if (method !== 'GET') {
      const body: unknown = init?.body ? JSON.parse(String(init.body)) : undefined
      changes.push({ method, path: address, body })
      return method === 'POST' ? saved() : new Response(null, { status: 204 })
    }
    if (address === PHOTOS) return json(photosStatus, photos)
    if (address.startsWith('/api/shared/files/')) return json(200, { url: `/link${address}` })
    if (address === '/api/crops/crop-cycles/21/activities') {
      return json(200, [
        { id: 31, activityType: 'WEEDING', activityDate: '2020-12-10' },
        { id: 32, activityType: 'PRUNING', activityDate: '2020-12-09' },
      ])
    }
    if (address === '/api/crops/crop-cycles/21/harvests') {
      return json(200, [
        { id: 41, harvestDate: '2020-12-20', quantity: 10, unit: { nameEn: 'Kilogram' } },
      ])
    }
    return json(200, [])
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderCard(cycle = beans) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter([{ path: '/', element: <CropCycleCard cycle={cycle} /> }])
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const press = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))
const choosePhoto = () =>
  userEvent.upload(
    screen.getByLabelText('Photo of the crop', { selector: 'input' }),
    new File(['test'], 'test.jpg', { type: 'image/jpeg' }),
  )
const saveButton = () => screen.getByRole('button', { name: 'Save photo' })

describe('Photos of crop records (ATC-023)', () => {
  it('adds a photo of the crop with a caption', async () => {
    renderCard()
    await press('Photos')
    expect(await screen.findByText('No photos of this crop yet.')).toBeInTheDocument()
    await press('Add a photo: Test beans')
    await choosePhoto()
    await userEvent.type(
      screen.getByLabelText('What does the photo show? (optional)'),
      ' Test leaves ',
    )
    await waitFor(() => expect(saveButton()).toBeEnabled())
    await userEvent.click(saveButton())

    expect(await screen.findByText('The photo is saved.')).toBeInTheDocument()
    expect(changes).toEqual([
      { method: 'POST', path: PHOTOS, body: { fileId: 50, caption: 'Test leaves' } },
    ])
  })

  it('cannot be saved while the photo is still uploading', async () => {
    let finish: (answer: Response) => void = () => undefined
    upload = () => new Promise((resolve) => (finish = resolve))
    renderCard()
    await press('Photos')
    await press('Add a photo: Test beans')
    await choosePhoto()

    expect(await screen.findByText('Uploading…')).toBeInTheDocument()
    expect(saveButton()).toBeDisabled()
    // The Enter key must not send the form either
    await userEvent.type(
      screen.getByLabelText('What does the photo show? (optional)'),
      'Test{Enter}',
    )
    expect(changes).toEqual([])

    finish(json(201, { fileId: 50 }))
    await waitFor(() => expect(saveButton()).toBeEnabled())
  })

  it('shows each photo with its own work and adds one to the right work', async () => {
    photos = [
      { id: 1, fileId: 11, caption: 'Test weeds', activityId: 31 },
      { id: 2, fileId: 12, caption: 'Test crop' },
    ]
    renderCard()
    await press('Farm work')

    expect(await screen.findByText('Test weeds')).toBeInTheDocument()
    expect(await screen.findByRole('img', { name: /^Photo 1: Weeding/ })).toHaveAttribute(
      'src',
      '/link/api/shared/files/11',
    )
    expect(screen.queryByText('Test crop')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /^Add a photo: Pruning/ }))
    await choosePhoto()
    await waitFor(() => expect(saveButton()).toBeEnabled())
    await userEvent.click(saveButton())
    await waitFor(() =>
      expect(changes.at(0)?.body).toEqual({ fileId: 50, caption: null, activityId: 32 }),
    )
  })

  it('has photos with a harvest', async () => {
    photos = [{ id: 1, fileId: 11, caption: 'Test sacks', harvestId: 41 }]
    renderCard()
    await press('Harvest')

    expect(await screen.findByText('Test sacks')).toBeInTheDocument()
  })

  it('takes no more than three photos for one record', async () => {
    photos = [1, 2, 3].map((id) => ({ id, fileId: 10 + id }))
    renderCard()
    await press('Photos')

    await waitFor(() => expect(screen.getAllByRole('img')).toHaveLength(3))
    expect(screen.queryByRole('button', { name: /^Add a photo/ })).not.toBeInTheDocument()
  })

  it('removes a photo and its file only after asking', async () => {
    photos = [{ id: 1, fileId: 11 }]
    renderCard()
    await press('Photos')
    await press('Remove photo 1: Test beans')
    await press('No, keep it')
    expect(changes).toEqual([])

    await press('Remove photo 1: Test beans')
    await press('Yes, remove it')

    expect(await screen.findByText('The photo is removed.')).toBeInTheDocument()
    expect(changes.map(({ method, path }) => `${method} ${path}`)).toEqual([
      `DELETE ${PHOTOS}/1`,
      'DELETE /api/shared/files/11',
    ])
  })

  it('deletes an uploaded photo when the farmer cancels', async () => {
    renderCard()
    await press('Photos')
    await press('Add a photo: Test beans')
    await choosePhoto()
    await waitFor(() => expect(saveButton()).toBeEnabled())
    await press('Cancel')

    expect(changes).toEqual([{ method: 'DELETE', path: '/api/shared/files/50', body: undefined }])
    expect(screen.getByRole('button', { name: 'Add a photo: Test beans' })).toBeInTheDocument()
  })

  it.each([
    [409, /have changed, or this crop is finished/],
    [404, /was not found/],
    [500, /could not be saved/],
  ])('keeps the photo in the form when saving fails with %i', async (status, text) => {
    saved = () => json(status, { status })
    renderCard()
    await press('Photos')
    await press('Add a photo: Test beans')
    await choosePhoto()
    await waitFor(() => expect(saveButton()).toBeEnabled())
    await userEvent.click(saveButton())

    expect(await screen.findByText(text)).toBeInTheDocument()
    await waitFor(() => expect(saveButton()).toBeEnabled())
  })

  it('shows the photos of a finished crop without buttons to change them', async () => {
    photos = [{ id: 1, fileId: 11, caption: 'Test crop' }]
    renderCard({ ...beans, status: 'COMPLETED' })
    await press('Photos')

    expect(await screen.findByText('Test crop')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /photo/i })).not.toBeInTheDocument()
  })

  it('says it once when the photos of the work cannot be loaded, and tries again', async () => {
    photosStatus = 500
    renderCard()
    await press('Farm work')
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('The photos could not be loaded')
    expect(screen.getByText('Weeding', { selector: 'span' })).toBeInTheDocument()

    photosStatus = 200
    await userEvent.click(within(alert).getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('button', { name: /^Add a photo: Weeding/ })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
