import { describe, expect, it } from 'vitest'
import { formatAmount, formatReportDate, formatRupees } from './format'

describe('formatRupees', () => {
  it('shows whole rupees without cents', () => {
    expect(formatRupees(380)).toBe('Rs 380')
  })

  it('adds thousands separators', () => {
    expect(formatRupees(1250)).toBe('Rs 1,250')
  })

  it('shows cents with two digits when there are any', () => {
    expect(formatRupees(380.5)).toBe('Rs 380.50')
  })
})

describe('formatAmount', () => {
  it('is the number without "Rs"', () => {
    expect(formatAmount(1400)).toBe('1,400')
  })
})

describe('formatReportDate', () => {
  it('shows the day like the Home prices card', () => {
    expect(formatReportDate('2026-10-14')).toBe('Wed 14 Oct')
  })

  it('never moves the date to another day', () => {
    expect(formatReportDate('2026-01-01')).toBe('Thu 1 Jan')
  })
})
