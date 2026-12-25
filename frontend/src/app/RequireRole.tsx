import { useTranslation } from 'react-i18next'
import { Navigate, Outlet, useLocation } from 'react-router'
import { refreshAccessToken } from '../api/client'
import { Button, EmptyState } from '../components/ui'
import { hasAnyRole, hasNoRole, useSessionStore, type Role } from '../stores/session'
import { NoAccessPage } from './pages/NoAccessPage'

type RequireRoleProps = {
  /** Who may open the pages inside; leave out for every signed-in user */
  roles?: readonly Role[]
}

/**
 * Lets only the right users open the pages inside (ATC-009). This only keeps people away from
 * pages that would not work for them: the server checks the role on every request itself.
 */
export function RequireRole({ roles }: Readonly<RequireRoleProps>) {
  const { t } = useTranslation()
  const location = useLocation()
  const status = useSessionStore((state) => state.status)
  const user = useSessionStore((state) => state.user)

  if (status === 'checking') {
    return <p role="status">{t('access.checking')}</p>
  }
  if (status === 'unreachable') {
    return (
      <EmptyState
        title={t('access.unreachableTitle')}
        text={t('access.unreachableText')}
        action={<Button onClick={() => void refreshAccessToken()}>{t('access.tryAgain')}</Button>}
      />
    )
  }
  if (status === 'signedOut') {
    // Kept in the browser's history, not in the address, so nobody can send a link that leads
    // to another place after signing in
    return <Navigate to="/sign-in" replace state={{ from: location.pathname + location.search }} />
  }
  if (roles && !hasAnyRole(user, roles)) {
    // Someone who waits for approval sees how far it is instead of a closed door (ATC-008)
    return hasNoRole(user) ? <Navigate to="/application" replace /> : <NoAccessPage />
  }
  // A new key starts the page again when someone else signed in in another tab, also with the
  // same role: nothing that the page loaded or kept for the last user stays on the screen
  return <Outlet key={user?.id} />
}
