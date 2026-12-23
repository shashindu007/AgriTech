import { useTranslation } from 'react-i18next'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { useSessionStore } from '../../../stores/session'
import { useSignOut } from '../api/session'
import styles from './AccountPages.module.css'

/** The user's own account and the way to sign out (ATC-002). */
export function ProfilePage() {
  const { t } = useTranslation('accounts')
  const user = useSessionStore((state) => state.user)
  const signOut = useSignOut()

  return (
    <div className={styles.page}>
      <PageHeader title={t('profile.title')} />
      <Card title={t('profile.signedInAs')}>
        <dl className={styles.details}>
          <dt>{t('profile.name')}</dt>
          <dd>{user?.fullName}</dd>
          <dt>{t('profile.email')}</dt>
          <dd>{user?.email}</dd>
        </dl>
        {signOut.isError && <Alert tone="error">{t('errors.signOutFailed')}</Alert>}
        <Button variant="secondary" disabled={signOut.isPending} onClick={() => signOut.mutate()}>
          {signOut.isPending ? t('profile.signingOut') : t('profile.signOut')}
        </Button>
      </Card>
    </div>
  )
}
