import { describe, expect, it } from 'vitest'
import {
  daysAfter,
  daysSince,
  formatAmount,
  formatFullDate,
  formatReportDate,
  formatRupees,
  formatUpdatedAt,
  todayInSriLanka,
} from './format'

// A fixed "today", so the tests do not change with the real date
const today = new Date(2026, 10, 25) // Wed 25 Nov 2026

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
    expect(formatReportDate('2026-10-14', today)).toBe('Wed 14 Oct')
  })

  it('never moves the date to another day', () => {
    expect(formatReportDate('2026-01-01', today)).toBe('Thu 1 Jan')
  })

  it('adds the year when the date is not from this year', () => {
    expect(formatReportDate('2025-10-14', today)).toBe('Tue 14 Oct 2025')
  })
})

describe('formatUpdatedAt', () => {
  it('shows the day and time in Sri Lanka time (UTC + 5:30)', () => {
    expect(formatUpdatedAt('2026-11-25T05:00:00Z', today)).toBe('Wed 25 Nov, 10:30 am')
  })

  it('moves to the next day when it is already after midnight in Sri Lanka', () => {
    expect(formatUpdatedAt('2026-11-24T19:00:00Z', today)).toBe('Wed 25 Nov, 12:30 am')
  })

  it('shows afternoon times with pm', () => {
    expect(formatUpdatedAt('2026-11-25T09:45:00Z', today)).toBe('Wed 25 Nov, 3:15 pm')
  })

  it('adds the year when the time is not from this year', () => {
    expect(formatUpdatedAt('2025-11-25T05:00:00Z', today)).toBe('Tue 25 Nov 2025, 10:30 am')
  })
})

describe('formatFullDate', () => {
  it('always has the year, because a paper is read later', () => {
    expect(formatFullDate('2026-10-14')).toBe('14 Oct 2026')
    expect(formatFullDate('')).toBe('')
  })
})

describe('daysSince', () => {
  it('is 0 for today', () => {
    expect(daysSince('2026-11-25', today)).toBe(0)
  })

  it('counts whole days back', () => {
    expect(daysSince('2026-11-18', today)).toBe(7)
  })

  it('counts across a year end', () => {
    expect(daysSince('2026-12-30', new Date(2027, 0, 2))).toBe(3)
  })
})

describe('daysAfter', () => {
  it('counts into the next month and year', () => {
    expect(daysAfter('2026-12-24', 0)).toBe('2026-12-24')
    expect(daysAfter('2026-12-24', 30)).toBe('2027-01-23')
    expect(daysAfter('2028-02-28', 1)).toBe('2028-02-29')
  })
})

describe('todayInSriLanka', () => {
  it('uses the Sri Lanka day, which can be a day ahead of UTC', () => {
    // 20:00 UTC on 24 Nov is already 01:30 on 25 Nov in Sri Lanka
    expect(todayInSriLanka(new Date('2026-11-24T20:00:00Z'))).toBe('2026-11-25')
    expect(todayInSriLanka(new Date('2026-11-24T10:00:00Z'))).toBe('2026-11-24')
  })
})
