import { describe, expect, it } from 'vitest'
import { isDateTime, toFieldValue, toInstant } from './sriLankaTime'

describe('Sri Lanka time in form fields', () => {
  it('sends a typed time as Sri Lanka time, also across midnight in UTC', () => {
    expect(toInstant('2026-12-22T10:00')).toBe('2026-12-22T04:30:00.000Z')
    expect(toInstant('2027-01-01T03:00')).toBe('2026-12-31T21:30:00.000Z')
  })

  it.each([
    ['2026-12-22T10:00', true],
    ['20262-12-22T10:00', false],
    ['', false],
  ])('knows whether "%s" is a real time', (typed, real) => {
    expect(isDateTime(typed)).toBe(real)
  })

  it('shows a server time as Sri Lanka time', () => {
    expect(toFieldValue('2026-12-31T21:30:00Z')).toBe('2027-01-01T03:00')
    expect(toFieldValue(undefined)).toBe('')
  })
})
