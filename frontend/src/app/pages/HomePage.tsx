import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { hasAnyRole, useSessionStore } from '../../stores/session'
import { WEATHER_ROLES } from '../navigation'
import { PlaceholderPage } from './PlaceholderPage'

/** Stands in for the real Home page. Shows the next step that fits who is looking. */
export function HomePage() {
  const { t } = useTranslation()
  const status = useSessionStore((state) => state.status)
  const user = useSessionStore((state) => state.user)

  return <PlaceholderPage title={t('nav.home')} action={action()} />

  function action() {
    if (status === 'signedOut') {
      return <Link to="/sign-in">{t('nav.signIn')}</Link>
    }
    // The phone menu has no place for Weather, so phones open it from here until the real Home
    // page with its weather card exists
    if (hasAnyRole(user, WEATHER_ROLES)) {
      return <Link to="/weather">{t('page.openWeather')}</Link>
    }
    return undefined
  }
}
