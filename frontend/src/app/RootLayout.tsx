import { useTranslation } from 'react-i18next'
import { Outlet } from 'react-router'
import { AccountLink } from '../components/layout/AccountLink'
import { LanguageSwitcher } from '../components/layout/LanguageSwitcher'
import { AppLayout } from '../components/ui'
import { NotificationBell } from '../features/notifications'
import { useSessionStore } from '../stores/session'
import { pcMenu, phoneMenu } from './navigation'

/** The layout around every page; the current page is shown where <Outlet /> is. */
export function RootLayout() {
  const { t } = useTranslation()
  const status = useSessionStore((state) => state.status)
  const user = useSessionStore((state) => state.user)

  return (
    <AppLayout
      labels={{
        appName: t('app.name'),
        skipToContent: t('layout.skipToContent'),
        mainMenu: t('layout.mainMenu'),
        phoneMenu: t('layout.phoneMenu'),
      }}
      mainNav={pcMenu(user).map(({ to, label }) => ({ to, label: t(label) }))}
      phoneNav={phoneMenu(status, user).map(({ to, label, icon }) => ({
        to,
        label: t(label),
        icon,
      }))}
      headerEnd={
        <>
          <LanguageSwitcher />
          <NotificationBell />
          <AccountLink />
        </>
      }
    >
      <Outlet />
    </AppLayout>
  )
}
