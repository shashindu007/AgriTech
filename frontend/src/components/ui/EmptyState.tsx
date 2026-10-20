import type { ReactNode } from 'react'
import styles from './EmptyState.module.css'

type EmptyStateProps = {
  /** What is missing, for example "No plots yet" */
  title: string
  /** What the user can do next */
  text?: string
  /** Usually one Button that starts the next step */
  action?: ReactNode
}

/** Shown instead of a list when there is nothing to show yet. */
export function EmptyState({ title, text, action }: EmptyStateProps) {
  return (
    <div className={styles.empty}>
      <p className={styles.title}>{title}</p>
      {text && <p className={styles.text}>{text}</p>}
      {action && <div className={styles.action}>{action}</div>}
    </div>
  )
}
