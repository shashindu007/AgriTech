import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { useRecordIncome } from '../api/mutations'
import { useCycleCosts, useIncome } from '../api/queries'
import { IncomeForm } from '../components/IncomeForm'
import { IncomeList } from '../components/IncomeList'
import styles from './CropCostsPage.module.css'

/** What a failed save means for the farmer: a key in finance.json (income.problem.*). */
function problemKey(error: unknown): 'checkFields' | 'cropNotFound' | 'saveFailed' {
  if (error instanceof ApiError && error.status === 400) return 'checkFields'
  if (error instanceof ApiError && error.status === 404) return 'cropNotFound'
  return 'saveFailed'
}

/** My income (ATC-027): money from produce sales and other farm income, and a form to add more. */
export function IncomePage() {
  const { t } = useTranslation('finance')
  const income = useIncome()
  const cycles = useCycleCosts()
  const save = useRecordIncome()
  const [adding, setAdding] = useState(false)
  const failed = income.error
  const noAccess = failed instanceof ApiError && (failed.status === 401 || failed.status === 403)

  const open = () => {
    save.reset()
    setAdding(true)
  }

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('income.noAccessText')}
        </Alert>
      )
    }
    return (
      <>
        {save.isSuccess && <Alert tone="success">{t('income.saved')}</Alert>}
        <FocusBox shown={adding}>
          {adding ? (
            <Card title={t('income.add')}>
              {save.error && (
                <Alert tone="error">{t(`income.problem.${problemKey(save.error)}`)}</Alert>
              )}
              <IncomeForm
                cycles={cycles.data ?? []}
                cropsFailed={cycles.isError}
                onSave={(values) => save.mutate(values, { onSuccess: () => setAdding(false) })}
                onClose={() => setAdding(false)}
                pending={save.isPending}
              />
            </Card>
          ) : (
            <Button withIcon onClick={open}>
              {t('income.add')}
            </Button>
          )}
        </FocusBox>
        {/* When only a reload fails, the list stays, but the farmer knows it may be old */}
        {failed && (
          <Alert tone="error" title={t('income.loadErrorTitle')}>
            <p>{t('page.loadErrorText')}</p>
            <Button variant="secondary" onClick={() => void income.refetch()}>
              {t('page.retry')}
            </Button>
          </Alert>
        )}
        {income.data?.length === 0 && (
          <EmptyState title={t('income.emptyTitle')} text={t('income.emptyText')} />
        )}
        {(income.data?.length ?? 0) > 0 && <IncomeList income={income.data ?? []} />}
        {income.isPending && <p role="status">{t('income.loading')}</p>}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/farm" className={styles.link}>
        {t('page.back')}
      </Link>
      <PageHeader
        title={t('income.title')}
        subtitle={t('income.intro')}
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
