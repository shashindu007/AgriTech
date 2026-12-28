import { useTranslation } from 'react-i18next'
import { Card } from '../ui'
import styles from './VerificationRules.module.css'

export type VerifiedRole = 'FARMER' | 'BUYER' | 'DEALER' | 'OFFICER'

/** How administrators verify people, shown to users and to administrators (ATC-091). */
export function VerificationRules({
  roles,
  className,
}: Readonly<{ roles: VerifiedRole[]; className?: string }>) {
  const { t } = useTranslation()

  return (
    <Card title={t('verificationRules.title')} tone="tint" className={className}>
      <ul className={styles.rules}>
        {roles.map((role) => (
          <li key={role}>{t(`verificationRules.${role}`)}</li>
        ))}
        <li>{t('verificationRules.removal')}</li>
      </ul>
    </Card>
  )
}
