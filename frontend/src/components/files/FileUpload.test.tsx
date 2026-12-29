import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MAX_FILE_BYTES } from '../../api/files'
import { FileUpload } from './FileUpload'

let requests: string[]
let uploadAnswer: () => Response | Promise<Response>

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status })
}

beforeEach(() => {
  requests = []
  uploadAnswer = () => json(201, { fileId: 7 })
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    requests.push(`${method} ${path}`)
    if (method === 'POST') return uploadAnswer()
    if (method === 'DELETE') return new Response(null, { status: 204 })
    return json(200, { url: '/signed-link', expiresAt: '2026-12-24T10:00:00Z' })
  })
  // jsdom has no object URLs
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function Form({ start = [], max }: Readonly<{ start?: number[]; max?: number }>) {
  const [ids, setIds] = useState(start)
  const [uploading, setUploading] = useState(false)
  return (
    <>
      <FileUpload
        label="Certificate"
        purpose="VERIFICATION_DOCUMENT"
        value={ids}
        onChange={setIds}
        onUploadingChange={setUploading}
        max={max}
      />
      <output>{ids.join(',')}</output>
      <button disabled={uploading}>Save</button>
    </>
  )
}

function renderForm(props: Parameters<typeof Form>[0] = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <Form {...props} />
    </QueryClientProvider>,
  )
}

const photo = (size = 10, type = 'image/jpeg') =>
  new File([new Uint8Array(size)], 'photo.jpg', { type })

/** Also takes files that the "accept" list would hide: a user can still pick "All files" */
const choose = (file: File) =>
  userEvent.upload(screen.getByLabelText('Certificate', { selector: 'input' }), file, {
    applyAccept: false,
  })

describe('FileUpload', () => {
  it('uploads a photo at once and shows it', async () => {
    renderForm()

    await choose(photo())

    expect(await screen.findByRole('img', { name: 'Photo 1' })).toHaveAttribute(
      'src',
      'blob:preview',
    )
    expect(requests).toEqual(['POST /api/shared/files?purpose=VERIFICATION_DOCUMENT'])
    expect(screen.getByText('7')).toBeInTheDocument()
    // One photo is the most here
    expect(screen.queryByRole('button', { name: 'Choose a photo' })).not.toBeInTheDocument()
  })

  it('says that it is uploading', async () => {
    let finish = (_: Response) => {}
    uploadAnswer = () => new Promise((done) => (finish = done))
    renderForm()

    await choose(photo())
    expect(await screen.findByRole('button', { name: 'Uploading…' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()

    finish(json(201, { fileId: 7 }))
    expect(await screen.findByRole('img')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled())
  })

  it('removes an unused photo from the server too', async () => {
    const { unmount } = renderForm()
    await choose(photo())

    await userEvent.click(await screen.findByRole('button', { name: 'Remove photo 1' }))

    expect(screen.queryByRole('img')).not.toBeInTheDocument()
    await waitFor(() => expect(requests).toContain('DELETE /api/shared/files/7'))
    unmount()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview')
  })

  it('shows a saved photo with a link, and does not delete it when it is taken off', async () => {
    renderForm({ start: [3], max: 2 })

    expect(await screen.findByRole('img', { name: 'Photo 1' })).toHaveAttribute(
      'src',
      '/signed-link',
    )
    await userEvent.click(screen.getByRole('button', { name: 'Remove photo 1' }))

    expect(requests).toEqual(['GET /api/shared/files/3'])
  })

  it.each([
    ['a PDF', photo(10, 'application/pdf'), 'Choose a JPEG or PNG photo.'],
    ['a large photo', photo(MAX_FILE_BYTES + 1), 'This photo is larger than 5 MB.'],
  ])('refuses %s without sending it', async (_case, file, text) => {
    renderForm()

    await choose(file)

    expect(screen.getByRole('alert')).toHaveTextContent(text)
    expect(requests).toEqual([])
  })

  it.each([
    [400, 'FILE_TYPE_NOT_ALLOWED', 'Choose a JPEG or PNG photo.'],
    [400, 'FILE_UNREADABLE', 'This photo is damaged.'],
    [429, 'TOO_MANY_REQUESTS', 'You uploaded many photos today.'],
    [503, 'SERVICE_UNAVAILABLE', 'Photos cannot be sent now. What you typed is still here.'],
    [500, 'INTERNAL_ERROR', 'Photos cannot be sent now.'],
    [403, 'FORBIDDEN', 'The photo could not be uploaded.'],
  ])('explains the answer %i %s of the server', async (status, code, text) => {
    uploadAnswer = () => json(status, { status, code })
    renderForm()

    await choose(photo())

    expect(await screen.findByRole('alert')).toHaveTextContent(text)
    // The next good photo clears the message
    uploadAnswer = () => json(201, { fileId: 8 })
    await choose(photo())
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
  })
})
