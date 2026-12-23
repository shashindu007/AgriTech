import { useTranslation } from 'react-i18next'
import { Link, Navigate, useSearchParams } from 'react-router'
import { Alert, PageHeader } from '../../../components/ui'
import { useSessionStore } from '../../../stores/session'
import { SignInForm } from '../components/SignInForm'
import styles from './AccountPages.module.css'

/** Sign-in (ATC-002). Someone who is already signed in goes on to Home. */
export function SignInPage() {
  const { t } = useTranslation('accounts')
  const [params] = useSearchParams()
  const signedIn = useSessionStore((state) => state.status === 'signedIn')

  if (signedIn) {
    return <Navigate to="/" replace />
  }
  return (
    <div className={styles.page}>
      <PageHeader title={t('signIn.title')} subtitle={t('signIn.intro')} />
      {params.get('registered') === '1' && (
        <Alert tone="success" title={t('signIn.registeredTitle')}>
          {t('signIn.registeredText')}
        </Alert>
      )}
      <SignInForm />
      <p className={styles.switch}>
        {t('signIn.noAccount')} <Link to="/register">{t('signIn.register')}</Link>
      </p>
    </div>
  )
}
