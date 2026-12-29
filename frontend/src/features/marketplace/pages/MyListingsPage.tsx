import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useMyListings } from '../api/queries'
import { ListingCard } from '../components/ListingCard'
import { ListingEditor } from '../components/ListingEditor'
import styles from './MyListingsPage.module.css'

/**
 * My listings (ATC-054): the produce the signed-in farmer wants to sell. The server shows each
 * farmer only their own and checks this on every request.
 */
export function MyListingsPage() {
  const { t } = useTranslation('marketplace')
  const listings = useMyListings()
  const [creating, setCreating] = useState(false)

  const failed = listings.error
  // When only a reload fails, the listings and an open form stay: nobody loses what they typed
  const nothingToShow = failed !== null && !listings.data
  const noAccess = isNoAccess(failed)

  const createButton = (
    <Button withIcon onClick={() => setCreating(true)}>
      {t('page.create')}
    </Button>
  )

  const content = () => {
    if (noAccess) {
      return (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      )
    }
    if (nothingToShow) {
      return (
        <Alert tone="error" title={t('page.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void listings.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      )
    }
    if (!listings.data) return <p role="status">{t('page.loading')}</p>
    if (listings.data.length === 0 && !creating) {
      return (
        <EmptyState title={t('page.emptyTitle')} text={t('page.emptyText')} action={createButton} />
      )
    }
    return (
      <div className={styles.listings}>
        {creating && <ListingEditor onDone={() => setCreating(false)} />}
        {listings.data.map((listing) => (
          <ListingCard key={listing.id} listing={listing} />
        ))}
      </div>
    )
  }

  const showButton = !noAccess && (listings.data?.length ?? 0) > 0 && !creating
  return (
    <div className={styles.page}>
      <Link to="/market" className={styles.back}>
        {t('page.back')}
      </Link>
      <PageHeader
        title={t('page.title')}
        subtitle={t('page.intro')}
        actions={showButton ? createButton : undefined}
      />
      <OldDataNotice queries={[listings]} />
      {content()}
    </div>
  )
}
