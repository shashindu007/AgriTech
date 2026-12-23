import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert } from '../../../components/ui'

/** Why a change to a warning was not saved (ATC-035). Nothing is shown when there is no error. */
export function WarningSaveError({ error }: Readonly<{ error: Error | null }>) {
  const { t } = useTranslation('weather')
  if (!error) {
    return null
  }
  const kind = kindOf(error)
  return (
    <Alert tone="error" title={t(`admin.errors.${kind}Title`)}>
      {t(`admin.errors.${kind}Text`)}
    </Alert>
  )
}

function kindOf(error: Error): 'conflict' | 'noAccess' | 'invalid' | 'send' {
  if (error instanceof ApiError) {
    if (error.status === 409) {
      return 'conflict'
    }
    if (error.status === 401 || error.status === 403) {
      return 'noAccess'
    }
    if (error.code === 'VALIDATION_FAILED') {
      return 'invalid'
    }
  }
  return 'send'
}
