import type { PriceTrendPoint, PriceTrendSeries } from '../api/trendQueries'

/**
 * One point for the chart. {@code time} is the report day, so the axis is a real time line:
 * a week without reports takes a week of space and is never squeezed away.
 */
export type ChartPoint = {
  time: number
  /** The report date from the server, for example "2026-11-10". Empty on a break. */
  reportDate: string
  avg: number | null
  min: number | null
  max: number | null
  /** An empty point that breaks the line where reports are missing (no price is made up). */
  isBreak: boolean
}

/** A server date ("2026-11-10") as a calendar day, so the time zone can never move it. */
export function dayTime(isoDate: string): number {
  const [year, month, day] = isoDate.split('-').map(Number)
  return new Date(year, month - 1, day).getTime()
}

/**
 * The points of one line for the chart, oldest first. Where the server says reports are
 * missing for longer than the source's schedule allows (afterGap), an empty point is put in
 * between, so the line stops there instead of drawing across the missing period.
 */
export function toChartPoints(points: readonly PriceTrendPoint[]): ChartPoint[] {
  const chart: ChartPoint[] = []
  let previous: ChartPoint | undefined
  for (const point of points) {
    if (!point.reportDate) {
      continue
    }
    const current: ChartPoint = {
      time: dayTime(point.reportDate),
      reportDate: point.reportDate,
      avg: point.priceAvgLkr ?? null,
      min: point.priceMinLkr ?? null,
      max: point.priceMaxLkr ?? null,
      isBreak: false,
    }
    if (point.afterGap && previous) {
      chart.push({
        time: (previous.time + current.time) / 2,
        reportDate: '',
        avg: null,
        min: null,
        max: null,
        isBreak: true,
      })
    }
    chart.push(current)
    previous = current
  }
  return chart
}

/** Report dates with an average price: the ones the chart can draw. */
export function pricedPoints(series: PriceTrendSeries): PriceTrendPoint[] {
  return (series.points ?? []).filter(
    (point) => point.priceAvgLkr !== undefined && point.priceAvgLkr !== null,
  )
}

const dayAndMonth = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' })
const monthAndYear = new Intl.DateTimeFormat('en-GB', { month: 'short', year: 'numeric' })

/**
 * A date on the chart axis: "14 Oct", or "Oct 2025" when the chart covers more than one
 * year. A fixed format, so dates look the same in every language (docs/rules/frontend.md).
 */
export function formatAxisDate(time: number, manyYears: boolean): string {
  return (manyYears ? monthAndYear : dayAndMonth).format(new Date(time))
}
