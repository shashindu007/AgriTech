import type { HTMLAttributes, ReactNode } from 'react'
import styles from './Card.module.css'

type CardProps = HTMLAttributes<HTMLElement> & {
  /** Card title, shown as a heading */
  title?: string
  /** Something on the right of the title, for example a "See all" link */
  action?: ReactNode
  /** default = white; tint = green (Market card); ready = yellow border (ready to harvest) */
  tone?: 'default' | 'tint' | 'ready'
}

/** Big round white card: 24px corners on phone, 28px on PC, 1px border, no heavy shadow. */
export function Card({
  title,
  action,
  tone = 'default',
  className,
  children,
  ...props
}: CardProps) {
  return (
    <section
      className={[styles.card, styles[tone], className].filter(Boolean).join(' ')}
      data-tone={tone}
      {...props}
    >
      {(title || action) && (
        <div className={styles.header}>
          {title && <h3 className={styles.title}>{title}</h3>}
          {action}
        </div>
      )}
      {children}
    </section>
  )
}

/** A row inside a card: a grey "tile" with round corners, not a line. */
export function Tile({ className, children, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={[styles.tile, className].filter(Boolean).join(' ')} {...props}>
      {children}
    </div>
  )
}
