import type { TFunction } from 'i18next'
import type { MarketPrice } from '../api/queries'

export type Source = NonNullable<MarketPrice['source']>

/** Every different source in a list of prices, in the order they first appear. */
export function sourcesOf(prices: readonly MarketPrice[]): Source[] {
  const byCode = new Map<string, Source>()
  for (const { source } of prices) {
    if (source?.code && !byCode.has(source.code)) {
      byCode.set(source.code, source)
    }
  }
  return Array.from(byCode.values())
}

/** "HARTI · updated daily": who the prices come from and how often that source updates. */
export function sourceLabel(source: Source, t: TFunction<'prices'>): string {
  const name =
    source.code === 'HARTI' || source.code === 'ADMIN_MANUAL'
      ? t(`source.${source.code}`)
      : source.name
  // Always say how often the source updates (ATC-050). A source without a fixed schedule,
  // such as a report an administrator types in, says so instead of saying nothing.
  const frequency = source.updateFrequency
    ? t('group.updated', { frequency: t(`group.frequency.${source.updateFrequency}`) })
    : t('group.noSchedule')
  return `${name} · ${frequency}`
}
