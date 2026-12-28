import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import type { GuidanceDesk } from '../api/queries'
import { asksForSafetyCheck } from './serverErrors'
import type { VersionConflict } from './versionRules'
import styles from './AdminGuidance.module.css'

type ActionErrorProps = {
  error: Error | null
  /** A 409 because of another language version, when the page knows which one (ATC-046) */
  conflict?: VersionConflict
  /** Whose page this is; administrators when left out */
  desk?: GuidanceDesk
}

/**
 * Why a review step or save did not work (ATC-042). A 409 says what to do instead (for
 * example "Add the source before publishing"); the server's sentence is shown under a title in
 * the user's language. When another language version is the reason, it is explained in the
 * user's language too, with a link to that version. Nothing is shown when there is no error.
 */
export function ActionError({ error, conflict, desk = 'admin' }: Readonly<ActionErrorProps>) {
  const { t } = useTranslation('guidance')
  if (!error) {
    return null
  }
  if (error instanceof ApiError && error.status === 409) {
    return (
      <Alert tone="error" title={t('admin.errors.conflictTitle')}>
        {conflict?.version.language ? (
          <>
            <p className={styles.errorText}>
              {t(`admin.errors.${conflict.reason}`, {
                language: t(`admin.language.${conflict.version.language}`),
              })}
            </p>
            <Link to={`../${conflict.version.id}`} relative="path" className={styles.versionLink}>
              {t('admin.errors.openVersion', {
                language: t(`admin.language.${conflict.version.language}`),
              })}
            </Link>
          </>
        ) : (
          error.message
        )}
      </Alert>
    )
  }
  if (isNoAccess(error)) {
    const who = desk === 'admin' ? 'admin.state' : 'mine.state'
    return (
      <Alert tone="error" title={t(`${who}.noAccessTitle`)}>
        {t(`${who}.noAccessText`)}
      </Alert>
    )
  }
  if (asksForSafetyCheck(error)) {
    return (
      <Alert tone="error" title={t('admin.safety.title')}>
        {t('admin.errors.safetyCheckRequired')}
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
