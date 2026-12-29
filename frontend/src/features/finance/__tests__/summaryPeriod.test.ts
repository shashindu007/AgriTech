import { describe, expect, it } from 'vitest'
import { periodProblem, quickPeriod } from '../components/summaryPeriod'

describe('the days of a money summary (ATC-030)', () => {
  it.each([
    ['month', '2026-12-29', '2026-12-01'],
    ['quarter', '2026-12-29', '2026-10-01'],
    ['quarter', '2027-01-31', '2026-11-01'],
    ['year', '2026-12-29', '2026-01-01'],
    ['month', '2026-12-01', '2026-12-01'],
  ] as const)('%s on %s starts on %s and ends today', (kind, today, from) => {
    expect(quickPeriod(kind, today)).toEqual({ from, to: today })
  })

  it.each([
    ['2026-12-01', '2026-12-31'],
    ['2026-12-01', '2026-12-01'],
    ['2022-01-01', '2026-12-31'],
    ['2100-12-01', '2100-12-31'],
  ])('takes %s to %s', (from, to) => {
    expect(periodProblem({ from, to })).toBeUndefined()
  })

  it.each([
    ['', '2026-12-31', 'from', 'dateMissing'],
    ['2026-12-01', '', 'to', 'dateMissing'],
    ['0202-12-01', '2026-12-31', 'from', 'yearWrong'],
    ['2026-12-01', '20266-12-31', 'to', 'yearWrong'],
    ['soon', '2026-12-31', 'from', 'yearWrong'],
    ['2026-12-02', '2026-12-01', 'to', 'endBeforeStart'],
    ['2022-01-01', '2027-01-01', 'to', 'tooLong'],
  ])('refuses "%s" to "%s"', (from, to, field, key) => {
    expect(periodProblem({ from, to })).toEqual({ field, key })
  })
})
