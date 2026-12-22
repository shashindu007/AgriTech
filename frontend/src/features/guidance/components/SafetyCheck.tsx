import { useId, type InputHTMLAttributes, type Ref } from 'react'
import { useTranslation } from 'react-i18next'
import styles from './AdminGuidance.module.css'

type SafetyCheckProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'type' | 'id'> & {
  error?: string
  /** Lets React Hook Form reach the tick */
  ref?: Ref<HTMLInputElement>
}

/**
 * The admin confirms that a fluent Sinhala speaker checked the safety wording (ATC-046). A
 * wrong word in a safety instruction can harm people, and the app cannot judge a translation.
 */
export function SafetyCheck({ error, ...props }: Readonly<SafetyCheckProps>) {
  const { t } = useTranslation('guidance')
  const id = useId()
  return (
    <fieldset className={styles.fieldset}>
      <legend className={styles.legend}>{t('admin.safety.title')}</legend>
      <p className={styles.note}>{t('admin.safety.note')}</p>
      <label className={styles.check}>
        <input
          type="checkbox"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? id : undefined}
          {...props}
        />
        {t('admin.safety.checked')}
      </label>
      {error && (
        <p id={id} className={styles.error}>
          {error}
        </p>
      )}
    </fieldset>
  )
}
