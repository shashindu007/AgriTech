import { useTranslation } from 'react-i18next'
import type { AccountKind } from '../schemas/registerSchema'
import styles from './KindChoice.module.css'

const KINDS: readonly AccountKind[] = ['FARMER', 'BUYER', 'DEALER', 'OFFICER']

type KindChoiceProps = {
  value: AccountKind
  onChange: (kind: AccountKind) => void
  disabled?: boolean
}

/** "I am a …": the first question of the sign-up form. It decides which fields follow. */
export function KindChoice({ value, onChange, disabled }: Readonly<KindChoiceProps>) {
  const { t } = useTranslation('accounts')
  return (
    <fieldset className={styles.choice} disabled={disabled}>
      <legend className={styles.legend}>{t('register.kind')}</legend>
      {KINDS.map((kind) => (
        <label key={kind} className={styles.option}>
          <input
            type="radio"
            name="kind"
            value={kind}
            checked={kind === value}
            onChange={() => onChange(kind)}
          />
          {t(`register.kinds.${kind}`)}
        </label>
      ))}
    </fieldset>
  )
}
