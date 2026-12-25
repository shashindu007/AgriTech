import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { EmptyState, PageHeader } from '../../components/ui'

/** Shown to a signed-in user whose role may not open this page (ATC-009). */
export function NoAccessPage() {
  const { t } = useTranslation()
  return (
    <>
      <PageHeader title={t('access.noAccessTitle')} />
      <EmptyState title={t('access.noAccessText')} action={<Link to="/">{t('error.home')}</Link>} />
    </>
  )
}
