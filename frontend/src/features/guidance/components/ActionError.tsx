import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert } from '../../../components/ui'

/**
 * Why a review step or save did not work (ATC-042). A 409 says what to do instead (for
 * example "Add the source before publishing"); the server's sentence is shown under a title in
 * the admin's language. Nothing is shown when there is no error.
 */
export function ActionError({ error }: Readonly<{ error: Error | null }>) {
  const { t } = useTranslation('guidance')
  if (!error) {
    return null
  }
  if (error instanceof ApiError && error.status === 409) {
    return (
      <Alert tone="error" title={t('admin.errors.conflictTitle')}>
        {error.message}
      </Alert>
    )
  }
  if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
    return (
      <Alert tone="error" title={t('admin.state.noAccessTitle')}>
        {t('admin.state.noAccessText')}
      </Alert>
    )
  }
  if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
    return (
      <Alert tone="error" title={t('admin.errors.invalidTitle')}>
        {t('admin.errors.invalidText')}
      </Alert>
    )
  }
  return (
    <Alert tone="error" title={t('admin.errors.sendTitle')}>
      {t('admin.errors.sendText')}
    </Alert>
  )
}
