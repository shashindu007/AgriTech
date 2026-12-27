import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Badge, Card, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn } from '../../../lib/names'
import { useListingDetails } from '../api/queries'
import cardStyles from '../components/ListingCard.module.css'
import { ListingFacts } from '../components/ListingFacts'
import { ListingOffer } from '../components/ListingOffer'
import { ListingPhotos } from '../components/ListingPhotos'
import { MarketError } from '../components/MarketError'
import { isNoAccess } from '../components/noAccess'
import styles from './ListingDetailPage.module.css'

/**
 * One listing with everything a buyer needs to decide about an offer (ATC-059). The server sends
 * only listings that are for sale now, and never says who the farmer is.
 */
export function ListingDetailPage() {
  const { t } = useTranslation('marketplace')
  // Set by the link on the Market page (FoundListingCard); empty for a shared link
  const state = useLocation().state as { marketSearch?: string } | null
  // The browser keeps the place in the long list of the market, so start at the top
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [])

  return (
    <div className={styles.page}>
      <Link to={{ pathname: '/market', search: state?.marketSearch }} className={styles.back}>
        {t('page.back')}
      </Link>
      <Details id={readId(useParams().id ?? null)} />
    </div>
  )
}

function Details({ id }: Readonly<{ id: number | undefined }>) {
  const { t, i18n } = useTranslation('marketplace')
  const { data: listing, error, refetch } = useListingDetails(id)

  if (id === undefined || (error instanceof ApiError && error.status === 404)) {
    return (
      <Alert tone="warning" title={t('details.notForSaleTitle')}>
        {t('details.notForSaleText')}
      </Alert>
    )
  }
  if (error && (!listing || isNoAccess(error))) {
    return <MarketError error={error} onRetry={() => void refetch()} />
  }
  if (!listing) return <p role="status">{t('page.loading')}</p>

  return (
    <>
      <PageHeader title={nameIn(listing.crop, i18n.language)} />
      {/* When only a reload fails, the details stay, but the buyer knows they may be old */}
      {error && (
        <MarketError
          error={error}
          oldDataText={t('details.reloadError')}
          onRetry={() => void refetch()}
        />
      )}
      <Card title={t('details.about')} className={cardStyles.card}>
        <ListingPhotos crop={nameIn(listing.crop, i18n.language)} urls={listing.photoUrls} />
        <ListingFacts listing={listing} />
        <ListingOffer listing={listing} />
      </Card>
      <Card title={t('details.seller')} className={cardStyles.card}>
        {/* Nobody can be verified yet. ATC-060 shows the real status from the server here */}
        <p className={cardStyles.details}>
          <Badge>{t('details.notVerified')}</Badge>
          <span>{t('details.notVerifiedText')}</span>
        </p>
      </Card>
    </>
  )
}
