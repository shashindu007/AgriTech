import { EmptyState, PageHeader } from '../../components/ui'
import { pageTitles } from '../navigation'

/** Stands in for a feature page until its story is built (for example ATC-047 for Prices). */
export function PlaceholderPage({ title }: { title: string }) {
  return (
    <>
      <PageHeader title={title} />
      <EmptyState title={pageTitles.comingSoon} />
    </>
  )
}
