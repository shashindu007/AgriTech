import type { ReactNode } from 'react'
import styles from './Badge.module.css'

type BadgeProps = {
  /**
   * green = good/normal state (Flowering, Growing)
   * ready = ready to harvest (yellow, with a dot)
   * alert = a warning label (Before the rain)
   * neutral = plain information (Planned)
   * error = a problem
   */
  tone?: 'green' | 'ready' | 'alert' | 'neutral' | 'error'
  children: ReactNode
}

/** Small status label (pill). It is text, not a button. */
export function Badge({ tone = 'neutral', children }: BadgeProps) {
  return (
    <span className={`${styles.badge} ${styles[tone]}`} data-tone={tone}>
      {tone === 'ready' && <span className={styles.dot} aria-hidden="true" />}
      {children}
    </span>
  )
}
