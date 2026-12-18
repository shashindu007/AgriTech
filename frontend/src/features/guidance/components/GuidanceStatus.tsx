import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button } from '../../../components/ui'
import styles from '../pages/GuidancePages.module.css'

type GuidanceStatusProps = {
  /** The query is still loading */
  pending: boolean
  /** The query failed, or null */
  error: Error | null
  onRetry: () => void
}

/**
 * "Loading", or why guidance could not be shown: sign in needed (no retry, it would fail
 * again), or another failure with a retry. Shows nothing when there is data.
 */
export function GuidanceStatus({ pending, error, onRetry }: Readonly<GuidanceStatusProps>) {
  const { t } = useTranslation('guidance')

  if (error) {
    const noAccess = error instanceof ApiError && (error.status === 401 || error.status === 403)
    return (
      <div className={styles.error}>
        <Alert tone="error" title={t(noAccess ? 'state.noAccessTitle' : 'state.errorTitle')}>
          {t(noAccess ? 'state.noAccessText' : 'state.errorText')}
        </Alert>
        {!noAccess && (
          <Button variant="secondary" onClick={onRetry}>
            {t('state.retry')}
          </Button>
        )}
      </div>
    )
  }

  if (pending) {
    return (
      <p role="status" className={styles.loading}>
        {t('state.loading')}
      </p>
    )
  }

  return null
}
