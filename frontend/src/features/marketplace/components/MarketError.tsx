import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'
import styles from './MarketError.module.css'
import { isNoAccess } from '../../../lib/queryProblems'

type MarketErrorProps = {
  error: Error
  /** Set when earlier data is still on screen: says that it may be old */
  oldDataText?: string
  onRetry: () => void
}

/** Why the produce search or a listing could not be loaded, with a button to try again. */
export function MarketError({ error, oldDataText, onRetry }: Readonly<MarketErrorProps>) {
  const { t } = useTranslation('marketplace')
  if (isNoAccess(error)) {
    return (
      <Alert tone="error" title={t('search.noAccessTitle')}>
        {t('search.noAccessText')}
      </Alert>
    )
  }
  return (
    <div className={styles.error}>
      {oldDataText ? (
        <Alert tone="error">{oldDataText}</Alert>
      ) : (
        <Alert tone="error" title={t('search.errorTitle')}>
          {t('page.loadErrorText')}
        </Alert>
      )}
      <Button variant="secondary" onClick={onRetry}>
        {t('page.retry')}
      </Button>
    </div>
  )
}
