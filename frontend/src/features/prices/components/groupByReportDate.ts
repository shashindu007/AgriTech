import type { MarketPrice } from '../api/queries'

export type ReportDateGroup = {
  /** The report date from the server, for example "2026-10-14" */
  reportDate: string
  prices: MarketPrice[]
}

/**
 * Puts prices with the same report date together, so the date is shown once as a heading
 * instead of on every row. The server already sorts newest first; that order is kept.
 */
export function groupByReportDate(prices: readonly MarketPrice[]): ReportDateGroup[] {
  const groups = new Map<string, MarketPrice[]>()
  for (const price of prices) {
    const date = price.reportDate ?? ''
    const group = groups.get(date)
    if (group) {
      group.push(price)
    } else {
      groups.set(date, [price])
    }
  }
  return Array.from(groups, ([reportDate, items]) => ({ reportDate, prices: items }))
}
