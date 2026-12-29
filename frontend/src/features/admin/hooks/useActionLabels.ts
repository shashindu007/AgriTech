import { useTranslation } from 'react-i18next'

/** The name of an action in the user's language; a new action shows its code until it has one */
export function useActionLabels() {
  const { t } = useTranslation('admin')
  const known = t('auditLog.actions', { returnObjects: true }) as Record<string, string>
  return (action: string) => known[action] ?? action
}
