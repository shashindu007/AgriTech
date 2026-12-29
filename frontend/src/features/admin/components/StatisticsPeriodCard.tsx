import { lazy, Suspense } from 'react'
import { useTranslation } from 'react-i18next'
import { Card, Chip } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import { formatQuantity } from '../../../lib/quantity'
import { PERIODS, type PeriodDays, type StatisticsPeriod } from '../api/statisticsQueries'
import styles from './Statistics.module.css'
import { StatTile } from './StatTile'

const OrdersPerDayChart = lazy(() => import('./OrdersPerDayChart'))

type StatisticsPeriodCardProps = {
  period: StatisticsPeriod
  days: PeriodDays
  /** The numbers of another period are still shown */
  loading: boolean
  onDays: (days: PeriodDays) => void
}

/** What happened to orders in the last days, and a bar for every day. */
export function StatisticsPeriodCard({
  period,
  days,
  loading,
  onDays,
}: Readonly<StatisticsPeriodCardProps>) {
  const { t } = useTranslation('admin')
  const count = (value?: number) => formatQuantity(value ?? 0)
  const from = formatReportDate(period.from ?? '')
  const to = formatReportDate(period.to ?? '')

  return (
    <Card title={t('statistics.orders')}>
      <div className={styles.chips} role="group" aria-label={t('statistics.periodLabel')}>
        {PERIODS.map((choice) => (
          <Chip key={choice} selected={choice === days} onClick={() => onDays(choice)}>
            {t('statistics.lastDays', { days: choice })}
          </Chip>
        ))}
      </div>
      <p className={styles.quiet} role="status">
        {loading ? t('statistics.loading') : t('statistics.fromTo', { from, to })}
      </p>
      <dl className={styles.stats}>
        <StatTile
          label={t('statistics.newOrders')}
          value={count(period.newOrders)}
          note={t('statistics.newOrdersNote')}
        />
        <StatTile
          label={t('statistics.completed')}
          value={count(period.completedOrders)}
          note={t('statistics.completedNote')}
        />
        <StatTile
          label={t('statistics.completedValue')}
          value={formatRupees(period.completedValue ?? 0)}
          note={t('statistics.completedValueNote')}
        />
        <StatTile label={t('statistics.cancelled')} value={count(period.cancelledOrders)} />
      </dl>
      <h3 className={styles.heading}>{t('statistics.perDay')}</h3>
      {period.newOrders === 0 ? (
        <p>{t('statistics.noOrders')}</p>
      ) : (
        <Suspense
          fallback={
            <p className={styles.chartLoading} role="status">
              {t('statistics.chartLoading')}
            </p>
          }
        >
          <OrdersPerDayChart
            perDay={period.newOrdersPerDay ?? []}
            summary={t('statistics.summary', { count: period.newOrders ?? 0, from, to })}
          />
        </Suspense>
      )}
    </Card>
  )
}
