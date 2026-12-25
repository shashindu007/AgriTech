import { useTranslation } from 'react-i18next'
import { Link, Navigate, useLocation, useSearchParams } from 'react-router'
import { Alert, PageHeader } from '../../../components/ui'
import { useSessionStore } from '../../../stores/session'
import { SignInForm } from '../components/SignInForm'
import styles from './AccountPages.module.css'

/**
 * Sign-in (ATC-002), with the way to a new password (ATC-003). After signing in, the user goes to the page that asked for it (app/RequireRole),
 * or to Home.
 */
export function SignInPage() {
  const { t } = useTranslation('accounts')
  const [params] = useSearchParams()
  const { state } = useLocation() as { state: { from?: string } | null }
  const signedIn = useSessionStore((state) => state.status === 'signedIn')

  if (signedIn) {
    return <Navigate to={state?.from ?? '/'} replace />
  }
  return (
    <div className={styles.page}>
      <PageHeader title={t('signIn.title')} subtitle={t('signIn.intro')} />
      {params.get('registered') === '1' && (
        <Alert tone="success" title={t('signIn.registeredTitle')}>
          {t('signIn.registeredText')}
        </Alert>
      )}
      {params.get('registered') === 'waiting' && (
        <Alert tone="success" title={t('signIn.registeredTitle')}>
          {t('signIn.waitingText')}
        </Alert>
      )}
      {params.get('reset') === '1' && (
        <Alert tone="success" title={t('passwordReset.changedTitle')}>
          {t('passwordReset.changedText')}
        </Alert>
      )}
      <SignInForm />
      <p className={styles.switch}>
        <Link to="/forgot-password">{t('passwordReset.forgot')}</Link>
      </p>
      <p className={styles.switch}>
        {t('signIn.noAccount')} <Link to="/register">{t('signIn.register')}</Link>
      </p>
    </div>
  )
}
