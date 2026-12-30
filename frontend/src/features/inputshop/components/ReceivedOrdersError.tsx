import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'

type ReceivedOrdersErrorProps = { error: Error; onRetry: () => void }

/** Why the orders could not be loaded, with a button to try again (ATC-083). */
export function ReceivedOrdersError({ error, onRetry }: Readonly<ReceivedOrdersErrorProps>) {
  const { t } = useTranslation('dealerOrders')
  if (isNoAccess(error)) {
    return (
      <Alert tone="error" title={t('error.noAccessTitle')}>
        {t('error.noAccessText')}
      </Alert>
    )
  }
  return (
    <Alert tone="error" title={t('error.title')}>
      <p>{t('error.text')}</p>
      <Button variant="secondary" onClick={onRetry}>
        {t('error.retry')}
      </Button>
    </Alert>
  )
}
