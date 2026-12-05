import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, PageHeader } from '../../../components/ui'
import { usePriceFormOptions } from '../api/queries'
import { adminPriceOptions } from '../components/adminPriceOptions'
import { PriceEntryCard } from '../components/PriceEntryCard'
import { PriceUploadCard } from '../components/PriceUploadCard'
import styles from './AdminPricesPage.module.css'

/**
 * Admin page to add reference prices from a verified report (ATC-051): upload a CSV file, or
 * type one price. Only administrators may add prices; the server checks this on every request.
 */
export function AdminPricesPage() {
  const { t, i18n } = useTranslation('prices')
  const lists = usePriceFormOptions()

  const noAccess =
    lists.error instanceof ApiError && (lists.error.status === 401 || lists.error.status === 403)
  if (noAccess) {
    return (
      <div className={styles.page}>
        <PageHeader title={t('admin.page.title')} />
        <Alert tone="error" title={t('admin.state.noAccessTitle')}>
          {t('admin.state.noAccessText')}
        </Alert>
      </div>
    )
  }

  const options = adminPriceOptions(lists.data, i18n.language, t)
  const listsUnavailable = lists.isPending || lists.isError

  return (
    <div className={styles.page}>
      <PageHeader title={t('admin.page.title')} subtitle={t('admin.page.intro')} />
      {lists.isError && (
        <Alert tone="error" title={t('admin.state.sendErrorTitle')}>
          {t('admin.state.listsError')}
        </Alert>
      )}
      <PriceUploadCard sources={options.sources} listsUnavailable={listsUnavailable} />
      <PriceEntryCard options={options} listsUnavailable={listsUnavailable} />
    </div>
  )
}
