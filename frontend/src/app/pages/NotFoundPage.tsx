import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { EmptyState, PageHeader } from '../../components/ui'

/** Shown for an address that does not exist, inside the normal layout. */
export function NotFoundPage() {
  const { t } = useTranslation()
  return (
    <>
      <PageHeader title={t('page.notFound')} />
      <EmptyState title={t('page.notFoundText')} action={<Link to="/">{t('error.home')}</Link>} />
    </>
  )
}
