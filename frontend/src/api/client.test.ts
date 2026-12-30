import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../stores/session'
import { ApiError, REFRESH_URL, api, onUserChange, refreshAccessToken } from './client'

const fetchMock = vi.fn<typeof fetch>()

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function sentHeaders(callIndex: number): Headers {
  return new Headers(fetchMock.mock.calls[callIndex][1]?.headers)
}

function calledUrls(): string[] {
  return fetchMock.mock.calls.map(([url]) => String(url))
}

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock)
  useSessionStore.getState().clear()
})

afterEach(() => {
  fetchMock.mockReset()
  vi.unstubAllGlobals()
})

describe('api client', () => {
  it('adds the access token and sends cookies when signed in', async () => {
    useSessionStore.getState().setAccessToken('token-1')
    fetchMock.mockResolvedValueOnce(json(200, { id: 12 }))

    const plot = await api.get<{ id: number }>('/api/farms/plots/12')

    expect(plot).toEqual({ id: 12 })
    expect(sentHeaders(0).get('Authorization')).toBe('Bearer token-1')
    expect(fetchMock.mock.calls[0][1]?.credentials).toBe('include')
  })

  it('sends no Authorization header when signed out', async () => {
    fetchMock.mockResolvedValueOnce(json(200, []))

    await api.get('/api/prices/market-prices')

    expect(sentHeaders(0).has('Authorization')).toBe(false)
  })

  it('sends the body as JSON', async () => {
    fetchMock.mockResolvedValueOnce(json(201, { id: 5 }))

    await api.post('/api/farms/plots', { name: 'Plot A' })

    const init = fetchMock.mock.calls[0][1]
    expect(init?.method).toBe('POST')
    expect(init?.body).toBe('{"name":"Plot A"}')
    expect(sentHeaders(0).get('Content-Type')).toBe('application/json')
  })

  it('sends a file as multipart form data and lets the browser set the Content-Type', async () => {
    useSessionStore.getState().setAccessToken('token-1')
    fetchMock.mockResolvedValueOnce(json(201, { importId: 3 }))
    const form = new FormData()
    form.append('file', new File(['crop\n'], 'prices.csv', { type: 'text/csv' }))

    await api.upload('/api/admin/prices/imports', form)

    const init = fetchMock.mock.calls[0][1]
    expect(init?.method).toBe('POST')
    expect(init?.body).toBe(form)
    expect(sentHeaders(0).has('Content-Type')).toBe(false)
    expect(sentHeaders(0).get('Authorization')).toBe('Bearer token-1')
  })

  it('renews the token once on 401 and repeats the request', async () => {
    useSessionStore.getState().setAccessToken('old-token')
    fetchMock
      .mockResolvedValueOnce(json(401, { title: 'Unauthorized' }))
      .mockResolvedValueOnce(json(200, { accessToken: 'new-token' }))
      .mockResolvedValueOnce(json(200, { ok: true }))

    const result = await api.get('/api/farms/plots')

    expect(result).toEqual({ ok: true })
    expect(calledUrls()).toEqual(['/api/farms/plots', REFRESH_URL, '/api/farms/plots'])
    expect(sentHeaders(2).get('Authorization')).toBe('Bearer new-token')
    expect(useSessionStore.getState().accessToken).toBe('new-token')
  })

  it('keeps who is signed in when a renewal brings the user', async () => {
    fetchMock.mockResolvedValueOnce(
      json(200, { accessToken: 'token-1', user: { id: 7, fullName: 'Test Farmer', roles: [] } }),
    )

    await expect(refreshAccessToken()).resolves.toBe(true)

    expect(useSessionStore.getState()).toMatchObject({
      status: 'signedIn',
      accessToken: 'token-1',
      user: { id: 7, fullName: 'Test Farmer' },
    })
  })

  it('stays signed in when the server only says "too many requests" (ATC-100)', async () => {
    useSessionStore.getState().signIn('token-1', { id: 7, fullName: 'User A', roles: ['FARMER'] })
    fetchMock.mockResolvedValueOnce(json(429, { code: 'TOO_MANY_REQUESTS' }))

    await expect(refreshAccessToken()).resolves.toBe(false)

    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', user: { id: 7 } })
  })

  it('does not repeat a request as another user who signed in in another tab', async () => {
    const forget = vi.fn()
    onUserChange(forget)
    useSessionStore.getState().signIn('token-a', { id: 7, fullName: 'User A', roles: ['FARMER'] })
    fetchMock.mockResolvedValueOnce(json(401, {})).mockResolvedValueOnce(
      json(200, {
        accessToken: 'token-b',
        user: { id: 8, fullName: 'User B', roles: ['BUYER'] },
      }),
    )

    await expect(api.delete('/api/farms/plots/12')).rejects.toMatchObject({
      status: 401,
      code: 'USER_CHANGED',
    })

    expect(calledUrls()).toEqual(['/api/farms/plots/12', REFRESH_URL])
    expect(forget).toHaveBeenCalledOnce()
    expect(useSessionStore.getState()).toMatchObject({ accessToken: 'token-b', user: { id: 8 } })
    onUserChange(() => {})
  })

  it('does not repeat a slow request of the last user after the change to another user', async () => {
    useSessionStore.getState().signIn('token-a', { id: 7, fullName: 'User A', roles: ['FARMER'] })
    let answerSlowRequest: (response: Response) => void = () => {}
    fetchMock
      .mockImplementationOnce(() => new Promise((resolve) => (answerSlowRequest = resolve)))
      .mockResolvedValueOnce(
        json(200, {
          accessToken: 'token-b2',
          user: { id: 8, fullName: 'User B', roles: ['FARMER'] },
        }),
      )

    const slow = api.delete('/api/farms/plots/12')
    // Meanwhile another request already changed this tab to user B
    useSessionStore.getState().signIn('token-b', { id: 8, fullName: 'User B', roles: ['FARMER'] })
    answerSlowRequest(json(401, {}))

    await expect(slow).rejects.toMatchObject({ status: 401, code: 'USER_CHANGED' })
    expect(calledUrls()).toEqual(['/api/farms/plots/12', REFRESH_URL])
  })

  it('keeps the loaded data when the same user gets a new token', async () => {
    const forget = vi.fn()
    onUserChange(forget)
    useSessionStore.getState().signIn('token-a', { id: 7, fullName: 'User A', roles: ['FARMER'] })
    fetchMock
      .mockResolvedValueOnce(json(401, {}))
      .mockResolvedValueOnce(json(200, { accessToken: 'token-a2', user: { id: 7, roles: [] } }))
      .mockResolvedValueOnce(json(200, { ok: true }))

    await expect(api.get('/api/farms/plots')).resolves.toEqual({ ok: true })

    expect(forget).not.toHaveBeenCalled()
    onUserChange(() => {})
  })

  it.each([
    ['the connection is lost', () => Promise.reject(new TypeError('Failed to fetch'))],
    ['the server has a problem', () => Promise.resolve(json(503, {}))],
  ])('stays signed in when the token cannot be renewed because %s', async (_reason, answer) => {
    useSessionStore.getState().setAccessToken('old-token')
    fetchMock.mockResolvedValueOnce(json(401, {})).mockImplementationOnce(answer)

    await expect(api.get('/api/farms/plots')).rejects.toMatchObject({ status: 0 })

    expect(useSessionStore.getState()).toMatchObject({
      status: 'signedIn',
      accessToken: 'old-token',
    })
  })

  it('does not know who is signed in when the website opens without internet', async () => {
    useSessionStore.setState({ status: 'checking' })
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))

    await expect(refreshAccessToken()).resolves.toBe(false)

    expect(useSessionStore.getState().status).toBe('unreachable')
  })

  it('does not send an old access token when signing in or out', async () => {
    useSessionStore.getState().setAccessToken('old-token')
    fetchMock.mockImplementation(async () => json(200, {}))

    await api.post('/api/accounts/sign-in', {})
    await api.post('/api/accounts/auth/sign-out')

    expect(sentHeaders(0).has('Authorization')).toBe(false)
    expect(sentHeaders(1).has('Authorization')).toBe(false)
  })

  it('signs out and throws when the token cannot be renewed', async () => {
    useSessionStore.getState().setAccessToken('old-token')
    fetchMock
      .mockResolvedValueOnce(json(401, { title: 'Unauthorized' }))
      .mockResolvedValueOnce(json(401, { title: 'Unauthorized' }))

    const error = await api.get('/api/farms/plots').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(401)
    expect(useSessionStore.getState().accessToken).toBeNull()
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('does not renew again when the repeated request is also 401', async () => {
    fetchMock
      .mockResolvedValueOnce(json(401, {}))
      .mockResolvedValueOnce(json(200, { accessToken: 'new-token' }))
      .mockResolvedValueOnce(json(401, {}))

    await expect(api.get('/api/farms/plots')).rejects.toMatchObject({ status: 401 })
    expect(fetchMock).toHaveBeenCalledTimes(3)
  })

  it('uses one renewal for requests that fail at the same time', async () => {
    fetchMock.mockImplementation(async (url) => {
      if (url === REFRESH_URL) {
        return json(200, { accessToken: 'new-token' })
      }
      const headers = new Headers(fetchMock.mock.calls.at(-1)?.[1]?.headers)
      return headers.get('Authorization') === 'Bearer new-token' ? json(200, {}) : json(401, {})
    })

    await Promise.all([api.get('/api/farms/plots'), api.get('/api/crops/cycles')])

    expect(calledUrls().filter((url) => url === REFRESH_URL)).toHaveLength(1)
  })

  it.each([
    '/api/accounts/sign-in',
    '/api/accounts/register',
    '/api/accounts/register/dealer',
    '/api/accounts/auth/sign-out',
  ])('does not renew the token when %s returns 401', async (path) => {
    fetchMock.mockResolvedValueOnce(json(401, { title: 'Unauthorized' }))

    await expect(api.post(path, {})).rejects.toMatchObject({ status: 401 })
    expect(calledUrls()).toEqual([path])
  })

  it('turns a problem-details body into an ApiError', async () => {
    fetchMock.mockResolvedValueOnce(
      json(409, {
        title: 'Conflict',
        detail: 'Not enough quantity left.',
        code: 'QUANTITY_TOO_HIGH',
      }),
    )

    const error = (await api
      .post('/api/marketplace/offers/17/accept')
      .catch((e: unknown) => e)) as ApiError

    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(409)
    expect(error.message).toBe('Not enough quantity left.')
    expect(error.code).toBe('QUANTITY_TOO_HIGH')
  })

  it('reports a network failure with status 0', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))

    await expect(api.get('/api/weather/forecast')).rejects.toMatchObject({
      status: 0,
      code: 'NETWORK_ERROR',
    })
  })

  it('passes on a cancelled request with a custom reason instead of a network error', async () => {
    const controller = new AbortController()
    const reason = new Error('screen closed')
    fetchMock.mockImplementationOnce(async () => {
      controller.abort(reason)
      throw reason
    })

    await expect(api.get('/api/weather/forecast', controller.signal)).rejects.toBe(reason)
  })

  it('returns undefined for 204 No Content', async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }))

    await expect(api.delete('/api/farms/plots/12')).resolves.toBeUndefined()
  })
})
