import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { formatFullDate, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { isNoAccess } from '../../../lib/queryProblems'
import { useSessionStore } from '../../../stores/session'
import { useCycleCosts, useMoneySummary, type MoneySummary as Summary } from '../api/queries'
import { MoneySummary } from '../components/MoneySummary'
import styles from '../components/MoneySummary.module.css'
import { periodProblem } from '../components/summaryPeriod'
import { SummaryPicker } from '../components/SummaryPicker'
import { useSummaryAddress } from '../hooks/useSummaryAddress'

/**
 * My money summary (ATC-030): the saved costs and income between two days, for all crops or one. The
 * browser's own print window prints it or saves it as a PDF, so no file ever leaves the phone.
 */
export function MoneySummaryPage() {
  const { t, i18n } = useTranslation('finance')
  const today = todayInSriLanka()
  const { period, cropId, setPeriod, setCrop } = useSummaryAddress(today)
  const problem = periodProblem(period)
  const summary = useMoneySummary(period, cropId, !problem)
  const cycles = useCycleCosts()
  const name = useSessionStore((state) => state.user?.fullName)
  const crop = cycles.data?.find((cycle) => cycle.cropCycleId === cropId)

  /** Who, which crop and when: only on paper, because the page itself already says it */
  const paperHead = (
    <div className="print-only">
      {name && <p>{t('summary.farmer', { name })}</p>}
      {crop && (
        <p>
          {t('income.cropOnPlot', { crop: nameIn(crop.crop, i18n.language), plot: crop.plotName })}
        </p>
      )}
      <p>{t('summary.printedOn', { date: formatFullDate(today) })}</p>
      <p>{t('summary.ownRecords')}</p>
    </div>
  )

  const result = (data: Summary) => {
    if ((data.costCount ?? 0) + (data.incomeCount ?? 0) === 0) {
      return <EmptyState title={t('summary.emptyTitle')} text={t('summary.emptyText')} />
    }
    return (
      <>
        <div className={`${styles.actions} no-print`}>
          <Button onClick={() => window.print()}>{t('summary.print')}</Button>
          <p className={styles.soft}>{t('summary.printHint')}</p>
        </div>
        {paperHead}
        <MoneySummary summary={data} />
      </>
    )
  }

  /** Why there is no summary, with the next step */
  const failure = () => {
    if (summary.error instanceof ApiError && summary.error.status === 404) {
      return (
        <Alert tone="error" title={t('summary.noCropTitle')}>
          <Button variant="secondary" onClick={() => setCrop('')}>
            {t('summary.showAll')}
          </Button>
        </Alert>
      )
    }
    return (
      <Alert tone="error" title={t('summary.loadErrorTitle')}>
        <p>{t('page.loadErrorText')}</p>
        <Button variant="secondary" onClick={() => void summary.refetch()}>
          {t('page.retry')}
        </Button>
      </Alert>
    )
  }

  const content = () => {
    if (isNoAccess(summary.error)) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('summary.noAccessText')}
        </Alert>
      )
    }
    return (
      <>
        <SummaryPicker
          period={period}
          problem={problem}
          cropId={cropId}
          cycles={cycles.data ?? []}
          cropsFailed={cycles.isError && !cycles.data}
          today={today}
          onPeriod={setPeriod}
          onCrop={setCrop}
        />
        <OldDataNotice queries={[summary]} />
        {!problem && summary.data && result(summary.data)}
        {!problem && !summary.data && summary.isError && failure()}
        {!problem && summary.isPending && <p role="status">{t('summary.loading')}</p>}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/farm" className={`${styles.link} no-print`}>
        {t('page.back')}
      </Link>
      <PageHeader title={t('summary.title')} subtitle={t('summary.intro')} />
      {content()}
    </div>
  )
}
