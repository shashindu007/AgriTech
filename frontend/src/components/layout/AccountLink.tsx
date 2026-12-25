import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { useSessionStore } from '../../stores/session'
import { ProfileIcon } from '../ui/icons'
import styles from './AccountLink.module.css'

/**
 * Sign in, or the profile of who is signed in, in the PC header (AppLayout `headerEnd`). The
 * phone has the same link in the bottom menu. Shows nothing until we know which one is right.
 */
export function AccountLink() {
  const { t } = useTranslation()
  const status = useSessionStore((state) => state.status)

  if (status === 'signedIn') {
    return (
      <Link to="/profile" className={styles.link}>
        <ProfileIcon />
        {t('nav.profile')}
      </Link>
    )
  }
  if (status === 'signedOut') {
    return (
      <Link to="/sign-in" className={styles.link}>
        {t('nav.signIn')}
      </Link>
    )
  }
  return null
}
