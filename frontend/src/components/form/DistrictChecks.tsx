import { useId } from 'react'
import type { UseFormRegisterReturn } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { nameIn } from '../../lib/names'
import { Button } from '../ui'
import styles from './DistrictChecks.module.css'
import type { District } from './masterDataQueries'

type DistrictChecksProps = {
  legend: string
  hint?: string
  /** Active districts */
  districts: readonly District[]
  /** What was chosen before. It keeps a district that was deactivated later, with its checkbox. */
  saved?: readonly number[]
  /** The name of a deactivated district */
  deactivatedName: (id: number) => string
  /** One button that changes the whole choice; it gets the ids of all checkboxes */
  button: { label: string; onClick: (ids: string[]) => void }
  /** Connects the checkboxes to the form around them; their values are ids as text */
  field: UseFormRegisterReturn
  error?: string
}

/** Checkboxes to choose several districts, as in weather warnings (ATC-035) and announcements (ATC-095). */
export function DistrictChecks({
  legend,
  hint,
  districts,
  saved = [],
  deactivatedName,
  button,
  field,
  error,
}: Readonly<DistrictChecksProps>) {
  const { i18n } = useTranslation()
  const hintId = useId()
  const errorId = useId()
  const deactivated = saved.filter((id) => !districts.some((district) => district.id === id))
  const choices = [
    ...districts.map((district) => ({
      id: String(district.id),
      name: nameIn(district, i18n.language),
    })),
    ...deactivated.map((id) => ({ id: String(id), name: deactivatedName(id) })),
  ]
  const describedBy = [hint && hintId, error && errorId].filter(Boolean).join(' ') || undefined
  return (
    <fieldset className={styles.fieldset} aria-describedby={describedBy}>
      <legend className={styles.legend}>{legend}</legend>
      {hint && (
        <p id={hintId} className={styles.hint}>
          {hint}
        </p>
      )}
      <Button variant="secondary" onClick={() => button.onClick(choices.map(({ id }) => id))}>
        {button.label}
      </Button>
      <div className={styles.checks}>
        {choices.map(({ id, name }) => (
          <label key={id} className={styles.check}>
            <input type="checkbox" value={id} {...field} />
            {name}
          </label>
        ))}
      </div>
      {error && (
        <p id={errorId} role="alert" className={styles.error}>
          {error}
        </p>
      )}
    </fieldset>
  )
}
