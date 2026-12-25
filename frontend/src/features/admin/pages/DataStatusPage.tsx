import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, PageHeader } from '../../../components/ui'
import { useLatestPriceImports } from '../api/dataStatusQueries'
import styles from '../components/DataStatus.module.css'
import { ImportProblemsCard } from '../components/ImportProblemsCard'
import { PriceStatusCard } from '../components/PriceStatusCard'
import { WeatherStatusCard } from '../components/WeatherStatusCard'

/**
 * Whether the prices and the weather are fresh, and which imports had problems (ATC-094). Each card
 * loads on its own, so one that fails does not hide the others. The server lets only administrators
 * read it.
 */
export function DataStatusPage() {
  const { t } = useTranslation('admin')
  const { error } = useLatestPriceImports()
  const noAccess = error instanceof ApiError && (error.status === 401 || error.status === 403)
  return (
    <div className={styles.page}>
      <PageHeader title={t('dataStatus.title')} subtitle={t('dataStatus.intro')} />
      {noAccess ? (
        <Alert tone="error" title={t('dataStatus.noAccessTitle')}>
          {t('dataStatus.noAccessText')}
        </Alert>
      ) : (
        <>
          <PriceStatusCard />
          <WeatherStatusCard />
          <ImportProblemsCard />
        </>
      )}
    </div>
  )
}
