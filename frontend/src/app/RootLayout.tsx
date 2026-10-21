import { Outlet } from 'react-router'
import { AppLayout } from '../components/ui'
import { layoutLabels, mainNav, phoneNav } from './navigation'

/** The layout around every page; the current page is shown where <Outlet /> is. */
export function RootLayout() {
  return (
    <AppLayout labels={layoutLabels} mainNav={mainNav} phoneNav={phoneNav}>
      <Outlet />
    </AppLayout>
  )
}
