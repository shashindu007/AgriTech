import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { EmptyState, PageHeader } from '../../components/ui'

/** Stands in for a feature page until its story is built (for example ATC-047 for Prices). */
export function PlaceholderPage({
  title,
  action,
}: Readonly<{ title: string; action?: ReactNode }>) {
  const { t } = useTranslation()
  return (
    <>
      <PageHeader title={title} />
      <EmptyState title={t('page.comingSoon')} action={action} />
    </>
  )
}
