import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import { accessibilityProblems } from '../../test/axe'
import { OldDataNotice } from './OldDataNotice'

const failed = (status: number) => new ApiError(status, 'Test failure')
const query = (data: unknown, error: Error | null, loadedAt = '2026-12-20T04:30:00Z') => ({
  data,
  error,
  dataUpdatedAt: Date.parse(loadedAt),
  refetch: vi.fn(),
})

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-20T06:30:00Z'))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('OldDataNotice', () => {
  it('says when the data was loaded, the oldest time when there are several', async () => {
    render(
      <OldDataNotice
        queries={[query([], failed(503)), query([], failed(503), '2026-12-19T04:30:00Z')]}
      />,
    )

    const notice = screen.getByRole('status')
    expect(notice).toHaveTextContent('This may be out of date')
    expect(notice).toHaveTextContent('loaded on Sat 19 Dec, 10:00 am')
    expect(await accessibilityProblems()).toEqual([])
  })

  it('loads again only what failed', async () => {
    const good = query([], null)
    const old = query([], new TypeError('Failed to fetch'))
    render(<OldDataNotice queries={[good, old]} />)

    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(old.refetch).toHaveBeenCalledTimes(1)
    expect(good.refetch).not.toHaveBeenCalled()
  })

  it.each([
    ['the data is new', query([], null)],
    ['nothing was ever loaded', query(undefined, failed(503))],
    ['the user is not signed in any more', query([], failed(401))],
    ['the user may not see it any more', query([], failed(403))],
  ])('shows nothing when %s', (_case, only) => {
    const { container } = render(<OldDataNotice queries={[only]} />)

    expect(container).toBeEmptyDOMElement()
  })
})
