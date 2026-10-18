import type { ComponentType, SVGProps } from 'react'
import { NavLink } from 'react-router'
import styles from './BottomNav.module.css'

export type NavItem = {
  /** Page address, for example /prices */
  to: string
  /** Text under the icon (from the language files once i18n is set up) */
  label: string
  icon: ComponentType<SVGProps<SVGSVGElement>>
}

type BottomNavProps = {
  /** Screen-reader name of this menu */
  label: string
  items: NavItem[]
}

/** Phone menu: a floating pill bar at the bottom (Final UI: 5 items). Hidden on PC. */
export function BottomNav({ label, items }: BottomNavProps) {
  return (
    <nav aria-label={label} className={styles.bar}>
      {items.map(({ to, label: itemLabel, icon: Icon }) => (
        <NavLink
          key={to}
          to={to}
          end={to === '/'}
          className={({ isActive }) => (isActive ? `${styles.item} ${styles.active}` : styles.item)}
        >
          <Icon />
          <span>{itemLabel}</span>
        </NavLink>
      ))}
    </nav>
  )
}
