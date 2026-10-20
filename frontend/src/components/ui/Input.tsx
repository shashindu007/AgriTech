import { useId, type InputHTMLAttributes, type Ref } from 'react'
import styles from './Input.module.css'

type InputProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> & {
  /** Always shown above the field (docs/rules/frontend.md: every field has a visible label) */
  label: string
  /** Extra help under the field, for example the unit */
  hint?: string
  /** Error message: says how to fix the problem. Shows a red border and the message. */
  error?: string
  /** Lets React Hook Form reach the input (React 19: ref is a normal prop) */
  ref?: Ref<HTMLInputElement>
}

/** Text field from the design system: 16px corners, at least 52px tall, 1.5px border. */
export function Input({ label, hint, error, className, ref, ...props }: InputProps) {
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const describedBy = [hint && hintId, error && errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className={[styles.field, className].filter(Boolean).join(' ')}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <input
        id={id}
        ref={ref}
        className={styles.input}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy}
        {...props}
      />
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
