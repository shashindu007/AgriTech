import { createContext, useContext, type HTMLAttributes, type ReactNode } from 'react'
import styles from './Card.module.css'

/** The heading level around a component: 1 is the page title */
const HeadingLevel = createContext(1)

type CardProps = HTMLAttributes<HTMLElement> & {
  /** Card title, shown as a heading */
  title?: string
  /** 3 when the card is below an h2 of the page, so screen readers hear the right structure */
  headingLevel?: 2 | 3
  /** Something on the right of the title, for example a "See all" link */
  action?: ReactNode
  /** default = white; tint = green (Market card); ready = yellow border (ready to harvest) */
  tone?: 'default' | 'tint' | 'ready'
}

/** Big round white card: 24px corners on phone, 28px on PC, 1px border, no heavy shadow. */
export function Card({
  title,
  headingLevel = 2,
  action,
  tone = 'default',
  className,
  children,
  ...props
}: CardProps) {
  const Heading = `h${headingLevel}` as const
  return (
    <section
      className={[styles.card, styles[tone], className].filter(Boolean).join(' ')}
      data-tone={tone}
      {...props}
    >
      {(title || action) && (
        <div className={styles.header}>
          {title && <Heading className={styles.title}>{title}</Heading>}
          {action}
        </div>
      )}
      {title ? <HeadingLevel value={headingLevel}>{children}</HeadingLevel> : children}
    </section>
  )
}

/** A heading inside a card, one level below the title of the card. Its size comes from the caller. */
export function CardSubheading({ children, ...props }: HTMLAttributes<HTMLHeadingElement>) {
  const Heading = `h${useContext(HeadingLevel) + 1}` as 'h2' | 'h3' | 'h4'
  return <Heading {...props}>{children}</Heading>
}

/** A row inside a card: a grey "tile" with round corners, not a line. */
export function Tile({ className, children, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={[styles.tile, className].filter(Boolean).join(' ')} {...props}>
      {children}
    </div>
  )
}
