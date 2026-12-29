import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Badge, Button, Card, CardSubheading } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { hasOldData } from '../../../lib/queryProblems'
import { useReferencePrices } from '../api/queries'
import { groupByReportDate } from './groupByReportDate'
import styles from './HomePrices.module.css'
import { isOldReport } from './isOldReport'
import { PriceRow } from './PriceRow'
import { sourceLabel, sourcesOf } from './sourceLabel'

/** A card shows only the first rows; the full list is on the Prices page */
const ROWS = 3

/** The newest reference prices on Home, each with its source and report date. */
export function HomePrices() {
  const { t } = useTranslation('prices')
  const prices = useReferencePrices(0)
  const { data, error, refetch } = prices
  const failed = error !== null && !hasOldData(prices)
  const items = failed ? [] : (data?.items ?? []).slice(0, ROWS)

  return (
    <Card
      title={t('home.title')}
      action={
        <Link to="/prices" className={styles.link}>
          {t('home.all')}
        </Link>
      }
    >
      <div className={styles.body}>
        <OldDataNotice queries={[prices]} />
        {failed && (
          <Alert tone="error" title={t('state.errorTitle')}>
            <p>{t('state.errorText')}</p>
            <Button variant="secondary" onClick={() => void refetch()}>
              {t('state.retry')}
            </Button>
          </Alert>
        )}
        {!data && !failed && <p role="status">{t('state.loading')}</p>}
        {data && !failed && items.length === 0 && <p>{t('state.emptyTitle')}</p>}
        {items.length > 0 && (
          <div>
            <PriceKindLabel kind="reference" />
          </div>
        )}
        {groupByReportDate(items).map(({ reportDate, prices }) => (
          <div key={reportDate} className={styles.group}>
            <CardSubheading className={styles.date}>
              {reportDate && formatReportDate(reportDate)}
            </CardSubheading>
            <p className={styles.sources}>
              {isOldReport(reportDate, prices) && <Badge tone="alert">{t('group.old')}</Badge>}
              {sourcesOf(prices).map((source) => (
                <Badge key={source.code} tone="green">
                  {sourceLabel(source, t)}
                </Badge>
              ))}
            </p>
            <ul className={styles.list}>
              {prices.map((price) => (
                <PriceRow key={price.id} price={price} />
              ))}
            </ul>
          </div>
        ))}
      </div>
    </Card>
  )
}
