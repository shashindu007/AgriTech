import type { ButtonHTMLAttributes } from 'react'
import styles from './Chip.module.css'

type ChipProps = Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'type'> & {
  /** The selected chip is filled green. Screen readers hear "pressed". */
  selected?: boolean
}

/** Filter chip: a pill you can tap to switch on or off, for example "Flowering". */
export function Chip({ selected = false, className, children, ...props }: ChipProps) {
  return (
    <button
      type="button"
      aria-pressed={selected}
      className={[styles.chip, selected && styles.selected, className].filter(Boolean).join(' ')}
      {...props}
    >
      {children}
    </button>
  )
}
