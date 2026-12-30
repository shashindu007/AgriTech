import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'

/** The farmer's orders could not be loaded, with a button to try again (ATC-082). */
export function PlacedOrdersError({ onRetry }: Readonly<{ onRetry: () => void }>) {
  const { t } = useTranslation('supplyOrders')
  return (
    <Alert tone="error" title={t('error.title')}>
      <p>{t('error.text')}</p>
      <Button variant="secondary" onClick={onRetry}>
        {t('error.retry')}
      </Button>
    </Alert>
  )
}
