import { useId, type Ref, type SelectHTMLAttributes } from 'react'
import styles from './Input.module.css'

type SelectProps = Omit<SelectHTMLAttributes<HTMLSelectElement>, 'id'> & {
  /** Always shown above the field (docs/rules/frontend.md: every field has a visible label) */
  label: string
  /** Extra help under the field */
  hint?: string
  /** Error message: says how to fix the problem. Shows a red border and the message. */
  error?: string
  /** Lets React Hook Form reach the select (React 19: ref is a normal prop) */
  ref?: Ref<HTMLSelectElement>
}

/**
 * Drop-down list from the design system. It looks like {@link Input} (same field styles) and
 * uses the browser's own list, so phones show their normal picker and it works with a keyboard.
 */
export function Select({ label, hint, error, className, ref, children, ...props }: SelectProps) {
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const describedBy = [hint && hintId, error && errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className={[styles.field, className].filter(Boolean).join(' ')}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <select
        id={id}
        ref={ref}
        className={`${styles.input} ${styles.select}`}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy}
        {...props}
      >
        {children}
      </select>
      {hint && (
        <p id={hintId} className={styles.hint}>
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className={styles.error}>
          {error}
        </p>
      )}
    </div>
  )
}
