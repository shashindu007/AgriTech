import type { ReactNode } from 'react'
import { usePageTitle } from '../../lib/usePageTitle'
import styles from './PageHeader.module.css'

type PageHeaderProps = {
  /** The page title (the only h1 on the page) */
  title: string
  /** Small line above the title, for example the greeting in Sinhala */
  eyebrow?: string
  /** Line under the title, for example the date and district */
  subtitle?: string
  /** Buttons on the right on PC, under the title on phone */
  actions?: ReactNode
}

/** Top of a page, which also names the browser tab: title 46px on PC / 30px on phone, weight 800 (docs/rules/ui-design.md). */
export function PageHeader({ title, eyebrow, subtitle, actions }: PageHeaderProps) {
  usePageTitle(title)
  return (
    <div className={styles.header}>
      <div className={styles.text}>
        {eyebrow && <p className={styles.eyebrow}>{eyebrow}</p>}
        <h1>{title}</h1>
        {subtitle && <p className={styles.subtitle}>{subtitle}</p>}
      </div>
      {actions && <div className={styles.actions}>{actions}</div>}
    </div>
  )
}
