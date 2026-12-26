import { useTranslation } from 'react-i18next'
import { Link, Navigate } from 'react-router'
import { hasAnyRole, hasNoRole, useSessionStore } from '../../stores/session'
import { WEATHER_ROLES } from '../navigation'
import { PlaceholderPage } from './PlaceholderPage'

/** Stands in for the real Home page. Shows the next step that fits who is looking. */
export function HomePage() {
  const { t } = useTranslation()
  const status = useSessionStore((state) => state.status)
  const user = useSessionStore((state) => state.user)

  // A dealer or officer who is not approved yet has only this page (ATC-008)
  if (status === 'signedIn' && hasNoRole(user)) {
    return <Navigate to="/application" replace />
  }
  return <PlaceholderPage title={t('nav.home')} action={action()} />

  function action() {
    if (status === 'signedOut') {
      return <Link to="/sign-in">{t('nav.signIn')}</Link>
    }
    // The phone menu has no place for Weather or Announcements, so phones open them from here until
    // the real Home page with its cards exists
    return (
      <>
        {hasAnyRole(user, WEATHER_ROLES) && (
          <p>
            <Link to="/weather">{t('page.openWeather')}</Link>
          </p>
        )}
        <p>
          <Link to="/announcements">{t('page.openAnnouncements')}</Link>
        </p>
      </>
    )
  }
}
