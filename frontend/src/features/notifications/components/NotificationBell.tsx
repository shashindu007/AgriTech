import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { BellIcon } from '../../../components/ui'
import { useSessionStore } from '../../../stores/session'
import { useUnreadCount } from '../api/notifications'
import styles from './NotificationBell.module.css'

/** More does not fit in the circle, and nobody needs the exact number */
const MOST_SHOWN = 99

/** The bell in the header with the number of unread notifications (ATC-085). */
export function NotificationBell() {
  const { t } = useTranslation('notifications')
  const signedIn = useSessionStore((state) => state.status === 'signedIn')
  const unread = useUnreadCount()

  if (!signedIn) return null
  return (
    <Link
      to="/notifications"
      className={styles.bell}
      aria-label={unread > 0 ? t('bell.unread', { number: unread }) : t('bell.none')}
    >
      <BellIcon />
      {unread > 0 && (
        <span className={styles.count} aria-hidden="true">
          {unread > MOST_SHOWN ? `${MOST_SHOWN}+` : unread}
        </span>
      )}
    </Link>
  )
}
