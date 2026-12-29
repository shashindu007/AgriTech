import { expect, it, vi } from 'vitest'
import { once } from './once'

it('makes the value at the first use, and only then', () => {
  const make = vi.fn(() => undefined)
  const value = once(make)
  expect(make).not.toHaveBeenCalled()

  value()
  value()

  expect(make).toHaveBeenCalledOnce()
})
