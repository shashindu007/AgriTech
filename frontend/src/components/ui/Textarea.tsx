import { useId, type Ref, type TextareaHTMLAttributes } from 'react'
import styles from './Input.module.css'

type TextareaProps = Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'id'> & {
  /** Always shown above the field (docs/rules/frontend.md: every field has a visible label) */
  label: string
  /** Extra help under the field */
  hint?: string
  /** Error message: says how to fix the problem. Shows a red border and the message. */
  error?: string
  /** Lets React Hook Form reach the field (React 19: ref is a normal prop) */
  ref?: Ref<HTMLTextAreaElement>
}

/**
 * A text field for several lines, such as the steps of an article. It looks like
 * {@link Input} (same field styles) and grows with its rows.
 */
export function Textarea({
  label,
  hint,
  error,
  className,
  ref,
  rows = 6,
  ...props
}: TextareaProps) {
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const describedBy = [hint && hintId, error && errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className={[styles.field, className].filter(Boolean).join(' ')}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <textarea
        id={id}
        ref={ref}
        rows={rows}
        className={`${styles.input} ${styles.textarea}`}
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
