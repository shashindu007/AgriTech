import { Outlet } from 'react-router'
import { AccountLink } from '../components/layout/AccountLink'
import { LanguageSwitcher } from '../components/layout/LanguageSwitcher'
import { AppLayout } from '../components/ui'
import { layoutLabels, mainNav, phoneNav } from './navigation'

/** The layout around every page; the current page is shown where <Outlet /> is. */
export function RootLayout() {
  return (
    <AppLayout
      labels={layoutLabels}
      mainNav={mainNav}
      phoneNav={phoneNav}
      headerEnd={
        <>
          <LanguageSwitcher />
          <AccountLink />
        </>
      }
    >
      <Outlet />
    </AppLayout>
  )
}
