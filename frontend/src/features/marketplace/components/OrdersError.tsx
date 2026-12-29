import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'
import styles from './MarketError.module.css'
import { isNoAccess } from '../../../lib/queryProblems'

type OrdersErrorProps = {
  error: Error
  /** Set when earlier data is still on screen: says that it may be old */
  oldDataText?: string
  onRetry: () => void
}

/** Why the orders could not be loaded, with a button to try again (ATC-070). */
export function OrdersError({ error, oldDataText, onRetry }: Readonly<OrdersErrorProps>) {
  const { t } = useTranslation('marketplace')
  if (isNoAccess(error)) {
    return (
      <Alert tone="error" title={t('orders.noAccessTitle')}>
        {t('orders.noAccessText')}
      </Alert>
    )
  }
  return (
    <div className={styles.error}>
      {oldDataText ? (
        <Alert tone="error">{oldDataText}</Alert>
      ) : (
        <Alert tone="error" title={t('orders.errorTitle')}>
          {t('page.loadErrorText')}
        </Alert>
      )}
      <Button variant="secondary" onClick={onRetry}>
        {t('page.retry')}
      </Button>
    </div>
  )
}
