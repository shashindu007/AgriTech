import { Link } from 'react-router'
import { EmptyState, PageHeader } from '../../components/ui'
import { pageTitles } from '../navigation'

/** Shown for an address that does not exist, inside the normal layout. */
export function NotFoundPage() {
  return (
    <>
      <PageHeader title={pageTitles.notFound} />
      <EmptyState
        title={pageTitles.notFoundText}
        action={<Link to="/">{pageTitles.backHome}</Link>}
      />
    </>
  )
}
