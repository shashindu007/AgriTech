import type { ButtonHTMLAttributes } from 'react'
import styles from './Button.module.css'
import { ArrowRightIcon, PlusIcon } from './icons'

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  /** primary = main action (green), secondary = other actions (white with a border) */
  variant?: 'primary' | 'secondary'
  /** Shows the icon circle of a main action: an arrow on primary, a plus on secondary */
  withIcon?: boolean
  /** Fills the width of its box, for example inside a card */
  fullWidth?: boolean
}

/**
 * Pill-shaped button from the design system (docs/rules/ui-design.md).
 * The text comes from the caller (an i18n key), never from this component.
 */
export function Button({
  variant = 'primary',
  withIcon = false,
  fullWidth = false,
  type = 'button',
  className,
  children,
  ...props
}: ButtonProps) {
  const Icon = variant === 'primary' ? ArrowRightIcon : PlusIcon
  const classes = [styles.button, styles[variant], fullWidth && styles.fullWidth, className]
    .filter(Boolean)
    .join(' ')

  return (
    <button type={type} className={classes} data-variant={variant} {...props}>
      {variant === 'secondary' && withIcon && (
        <span className={styles.iconCircle}>
          <Icon />
        </span>
      )}
      <span className={styles.label}>{children}</span>
      {variant === 'primary' && withIcon && (
        <span className={styles.iconCircle}>
          <Icon />
        </span>
      )}
    </button>
  )
}
