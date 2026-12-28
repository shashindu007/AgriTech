import type { ReactNode } from 'react'
import { Link, NavLink } from 'react-router'
import styles from './AppLayout.module.css'
import { BottomNav, type NavItem } from './BottomNav'
import { SproutIcon } from './icons'

export type AppLayoutLabels = {
  /** Name of the app next to the logo */
  appName: string
  /** First link for keyboard users: jumps over the menu to the page */
  skipToContent: string
  /** Screen-reader name of the header menu (PC) */
  mainMenu: string
  /** Screen-reader name of the bottom menu (phone) */
  phoneMenu: string
}

/** The page content: the skip link goes here, and so does the focus when a page opens */
export const MAIN_ID = 'main'

type AppLayoutProps = {
  labels: AppLayoutLabels
  /** Links in the header on PC, text only (Final UI: Home, My farm, Market, Prices, Guidance) */
  mainNav: Pick<NavItem, 'to' | 'label'>[]
  /** Links in the floating bottom bar on phone (Final UI: 5 items) */
  phoneNav: NavItem[]
  /** Right side of the header: language switch, notifications, profile (added by later tasks) */
  headerEnd?: ReactNode
  children: ReactNode
}

/**
 * The frame of every page (docs/rules/ui-design.md): a floating white pill header, the page,
 * and on phone a floating pill menu at the bottom. The page background is Ground.
 */
export function AppLayout({ labels, mainNav, phoneNav, headerEnd, children }: AppLayoutProps) {
  return (
    <div className={styles.shell}>
      <a href={`#${MAIN_ID}`} className={styles.skipLink}>
        {labels.skipToContent}
      </a>

      <header className={styles.header}>
        <Link to="/" className={styles.brand}>
          <span className={styles.logo}>
            <SproutIcon />
          </span>
          <span className={styles.appName}>{labels.appName}</span>
        </Link>

        <nav aria-label={labels.mainMenu} className={styles.nav}>
          {mainNav.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/'}
              className={({ isActive }) =>
                isActive ? `${styles.navLink} ${styles.active}` : styles.navLink
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        {headerEnd && <div className={styles.headerEnd}>{headerEnd}</div>}
      </header>

      <main id={MAIN_ID} className={styles.main} tabIndex={-1}>
        {children}
      </main>

      <BottomNav label={labels.phoneMenu} items={phoneNav} />
    </div>
  )
}
