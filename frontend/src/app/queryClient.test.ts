import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/client'
import { shouldRetry } from './queryClient'

describe('shouldRetry', () => {
  it('does not retry answers the server will repeat (4xx)', () => {
    expect(shouldRetry(0, new ApiError(404, 'Not found'))).toBe(false)
    expect(shouldRetry(0, new ApiError(403, 'Forbidden'))).toBe(false)
  })

  it('retries network and server errors up to 2 times', () => {
    const networkError = new ApiError(0, 'No connection')
    expect(shouldRetry(0, networkError)).toBe(true)
    expect(shouldRetry(1, new ApiError(503, 'Unavailable'))).toBe(true)
    expect(shouldRetry(2, networkError)).toBe(false)
  })
})
