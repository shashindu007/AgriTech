import { describe, expect, it } from 'vitest'
import { dayTime, formatAxisDate, toChartPoints } from '../components/trendChartData'

describe('trend chart data', () => {
  it('keeps every reported price, oldest first, on a real time line', () => {
    const points = toChartPoints([
      { reportDate: '2026-11-08', priceAvgLkr: 340, afterGap: false },
      { reportDate: '2026-11-09', priceAvgLkr: 350, priceMinLkr: 330, priceMaxLkr: 370 },
    ])

    expect(points.map((point) => point.avg)).toEqual([340, 350])
    expect(points[1]).toMatchObject({ min: 330, max: 370, isBreak: false })
    expect(points[1].time - points[0].time).toBe(dayTime('2026-11-09') - dayTime('2026-11-08'))
  })

  it('breaks the line where reports are missing, without making up a price', () => {
    const points = toChartPoints([
      { reportDate: '2026-11-08', priceAvgLkr: 340, afterGap: false },
      { reportDate: '2026-11-18', priceAvgLkr: 380, afterGap: true },
    ])

    expect(points).toHaveLength(3)
    expect(points[1]).toMatchObject({ isBreak: true, avg: null, min: null, max: null })
    expect(points[1].time).toBeGreaterThan(points[0].time)
    expect(points[1].time).toBeLessThan(points[2].time)
  })

  it('leaves a report without an average empty, so the line stops there too', () => {
    const points = toChartPoints([{ reportDate: '2026-11-08', priceMinLkr: 330, priceMaxLkr: 370 }])

    expect(points[0]).toMatchObject({ avg: null, min: 330, max: 370 })
  })

  it('skips a report without a date, because it has no place on the time line', () => {
    const points = toChartPoints([
      { priceAvgLkr: 340 },
      { reportDate: '2026-11-09', priceAvgLkr: 350 },
    ])

    expect(points.map((point) => point.reportDate)).toEqual(['2026-11-09'])
  })

  it('shows axis dates the same way in every language', () => {
    const time = dayTime('2026-10-14')

    expect(formatAxisDate(time, false)).toBe('14 Oct')
    expect(formatAxisDate(time, true)).toBe('Oct 2026')
  })
})
