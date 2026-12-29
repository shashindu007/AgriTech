import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { useCycleCosts, type CycleCosts } from '../api/queries'
import { CycleCostsCard } from '../components/CycleCostsCard'
import styles from './CropCostsPage.module.css'

/** All growing crops together; finished ones are left out, so the number is "this season" */
function growingTotal(cycles: readonly CycleCosts[]): number {
  return cycles
    .filter((cycle) => cycle.status === 'ACTIVE')
    .reduce((sum, cycle) => sum + (cycle.totalLkr ?? 0), 0)
}

/**
 * What my crops cost (ATC-026): the saved costs of each crop added up, with the kinds of cost.
 * Growing crops come first. The totals come from the server, so they always match the costs.
 */
export function CropCostsPage() {
  const { t } = useTranslation('finance')
  const costs = useCycleCosts()
  const failed = costs.error
  const noAccess = failed instanceof ApiError && (failed.status === 401 || failed.status === 403)

  const list = (cycles: readonly CycleCosts[]) => {
    if (cycles.length === 0) {
      return (
        <EmptyState
          title={t('page.emptyTitle')}
          text={t('page.emptyText')}
          action={
            <Link to="/farm/crops" className={styles.link}>
              {t('page.openCrops')}
            </Link>
          }
        />
      )
    }
    const growing = cycles.some((cycle) => cycle.status === 'ACTIVE')
    return (
      <>
        {growing && (
          <p className={styles.summary}>
            {t('page.growingTotal', { amount: formatRupees(growingTotal(cycles)) })}
          </p>
        )}
        <div className={styles.cards}>
          {cycles.map((cycle) => (
            <CycleCostsCard key={cycle.cropCycleId} cycle={cycle} />
          ))}
        </div>
      </>
    )
  }

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    return (
      <>
        {/* When only a reload fails, the totals stay, but the farmer knows they may be old */}
        {failed && (
          <Alert tone="error" title={t('page.loadErrorTitle')}>
            <p>{t('page.loadErrorText')}</p>
            <Button variant="secondary" onClick={() => void costs.refetch()}>
              {t('page.retry')}
            </Button>
          </Alert>
        )}
        {costs.data && list(costs.data)}
        {!costs.data && !failed && <p role="status">{t('page.loading')}</p>}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/farm" className={styles.link}>
        {t('page.back')}
      </Link>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={
          <Link to="/farm/summary" className={styles.link}>
            {t('summary.open')}
          </Link>
        }
      />
      {content()}
    </div>
  )
}
