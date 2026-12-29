import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, PageHeader } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { PERIODS, useStatistics } from '../api/statisticsQueries'
import styles from '../components/Statistics.module.css'
import { StatisticsNowCard } from '../components/StatisticsNowCard'
import { StatisticsPeriodCard } from '../components/StatisticsPeriodCard'

/**
 * How the platform is used (ATC-096): totals now, and of the last 7, 30 or 90 days. It names nobody.
 * The period is kept in the page address.
 */
export function StatisticsPage() {
  const { t } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const days = PERIODS.find((period) => String(period) === params.get('days')) ?? 30
  const { data, isError, error, isFetching, isPlaceholderData, refetch } = useStatistics(days)
  const noAccess = error instanceof ApiError && [401, 403].includes(error.status)

  return (
    <div className={styles.page}>
      <PageHeader title={t('statistics.title')} subtitle={t('statistics.intro')} />
      {noAccess && (
        <Alert tone="error" title={t('statistics.noAccessTitle')}>
          {t('auditLog.noAccessText')}
        </Alert>
      )}
      {isError && !noAccess && <Alert tone="error">{t('statistics.loadError')}</Alert>}
      {!data && !isError && <p role="status">{t('statistics.loading')}</p>}
      {data && !noAccess && (
        <>
          <StatisticsNowCard now={data.now ?? {}} />
          <StatisticsPeriodCard
            period={data.period ?? {}}
            days={days}
            loading={isPlaceholderData}
            onDays={(next) => setParams({ days: String(next) }, { replace: true })}
          />
        </>
      )}
      {!noAccess && (data || isError) && (
        <div className={styles.foot}>
          <p className={styles.quiet}>
            {data && t('statistics.readAt', { time: formatUpdatedAt(data.readAt ?? '') })}
          </p>
          <Button variant="secondary" disabled={isFetching} onClick={() => void refetch()}>
            {isFetching ? t('statistics.loading') : t('statistics.readAgain')}
          </Button>
        </div>
      )}
    </div>
  )
}
