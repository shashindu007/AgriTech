import { useState, type ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'
import { Button, Input } from '../../../components/ui'
import styles from './PasswordField.module.css'

/** A password with a button to show it while typing, which helps on a phone keyboard. */
export function PasswordField(props: Omit<ComponentProps<typeof Input>, 'type'>) {
  const { t } = useTranslation('accounts')
  const [shown, setShown] = useState(false)

  return (
    <div className={styles.password}>
      <Input {...props} type={shown ? 'text' : 'password'} />
      <Button
        variant="secondary"
        className={styles.toggle}
        aria-pressed={shown}
        onClick={() => setShown((value) => !value)}
      >
        {shown ? t('register.hidePassword') : t('register.showPassword')}
      </Button>
    </div>
  )
}
