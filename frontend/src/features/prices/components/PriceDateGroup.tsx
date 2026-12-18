import { useTranslation } from 'react-i18next'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Badge, Card } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import type { MarketPrice } from '../api/queries'
import type { ReportDateGroup } from './groupByReportDate'
import { isOldReport } from './isOldReport'
import { PriceRow } from './PriceRow'
import styles from './PriceDateGroup.module.css'

type Source = NonNullable<MarketPrice['source']>

/** Every different source in the group, in the order they first appear. */
function sourcesOf(prices: readonly MarketPrice[]): Source[] {
  const byCode = new Map<string, Source>()
  for (const { source } of prices) {
    if (source?.code && !byCode.has(source.code)) {
      byCode.set(source.code, source)
    }
  }
  return Array.from(byCode.values())
}

/**
 * All prices of one report date in one card. The date is the card title. The badges say that
 * these are reference prices (ATC-053, so they are never mistaken for an asking price or an
 * offer, even when the page intro has scrolled away), where they come from and how often that
 * source really updates (never "live").
 */
export function PriceDateGroup({ group }: Readonly<{ group: ReportDateGroup }>) {
  const { t } = useTranslation('prices')
  const date = group.reportDate ? formatReportDate(group.reportDate) : ''
  const old = isOldReport(group.reportDate, group.prices)

  const sourceLabel = (source: Source) => {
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

  return (
    <Card
      title={date}
      action={
        <span className={styles.sources}>
          <PriceKindLabel kind="reference" />
          {old && <Badge tone="alert">{t('group.old')}</Badge>}
          {sourcesOf(group.prices).map((source) => (
            <Badge key={source.code} tone="green">
              {sourceLabel(source)}
            </Badge>
          ))}
        </span>
      }
    >
      <ul className={styles.list} aria-label={t('group.listLabel', { date })}>
        {group.prices.map((price) => (
          <PriceRow key={price.id} price={price} />
        ))}
      </ul>
    </Card>
  )
}
