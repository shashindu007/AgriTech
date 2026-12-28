import { useTranslation } from 'react-i18next'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Badge, Card } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import type { ReportDateGroup } from './groupByReportDate'
import { isOldReport } from './isOldReport'
import { PriceRow } from './PriceRow'
import { sourceLabel, sourcesOf } from './sourceLabel'
import styles from './PriceDateGroup.module.css'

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

  return (
    <Card
      title={date}
      action={
        <span className={styles.sources}>
          <PriceKindLabel kind="reference" />
          {old && <Badge tone="alert">{t('group.old')}</Badge>}
          {sourcesOf(group.prices).map((source) => (
            <Badge key={source.code} tone="green">
              {sourceLabel(source, t)}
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
