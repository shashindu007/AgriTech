import type { ReactNode } from 'react'
import styles from './Alert.module.css'
import { CheckIcon, ErrorIcon, WarningIcon } from './icons'

type AlertProps = {
  /**
   * warning = a risk the user should know (weather, old data): yellow, never red alone.
   * error = something failed and needs the user's action.
   * success = something worked.
   */
  tone?: 'warning' | 'error' | 'success'
  title?: string
  children: ReactNode
}

const icons = { warning: WarningIcon, error: ErrorIcon, success: CheckIcon }

/** Message box with an icon. Errors are read out at once by screen readers (role="alert"). */
export function Alert({ tone = 'warning', title, children }: AlertProps) {
  const Icon = icons[tone]

  return (
    <div
      className={`${styles.alert} ${styles[tone]}`}
      role={tone === 'error' ? 'alert' : 'status'}
      data-tone={tone}
    >
      <span className={styles.icon}>
        <Icon />
      </span>
      <div className={styles.body}>
        {title && <p className={styles.title}>{title}</p>}
        <div>{children}</div>
      </div>
    </div>
  )
}
