import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn } from '../../../lib/names'
import { useListingDetails, type FoundListing } from '../api/queries'
import cardStyles from '../components/ListingCard.module.css'
import { ListingFacts } from '../components/ListingFacts'
import { ListingOffer } from '../components/ListingOffer'
import { ListingPhotos } from '../components/ListingPhotos'
import { MarketError } from '../components/MarketError'
import { isNoAccess } from '../../../lib/queryProblems'
import { reportButtonId } from '../components/reportButtonId'
import { ReportPanel } from '../components/ReportPanel'
import { VerifiedBadge } from '../components/VerifiedBadge'
import styles from './ListingDetailPage.module.css'

/**
 * One listing with everything a buyer needs to decide about an offer (ATC-059). The server sends
 * only listings that are for sale now, and never says who the farmer is. It can also be reported
 * (ATC-062): the open form belongs to the page, because the listing can stop being for sale.
 */
export function ListingDetailPage() {
  const { t } = useTranslation('marketplace')
  // Set by the link on the Market page (FoundListingCard); empty for a shared link
  const state = useLocation().state as { marketSearch?: string } | null
  // The browser keeps the place in the long list of the market, so start at the top
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [])

  const [report, setReport] = useState<{ listing: FoundListing; sent: boolean }>()
  const closed = useRef<FoundListing>(undefined)
  // The form is gone, so a keyboard user goes on from the button that opened it
  useEffect(() => {
    if (report || !closed.current) return
    document.getElementById(reportButtonId(closed.current))?.focus()
    closed.current = undefined
  }, [report])

  return (
    <div className={styles.page}>
      <Link to={{ pathname: '/market', search: state?.marketSearch }} className={styles.back}>
        {t('page.back')}
      </Link>
      <Details
        id={readId(useParams().id ?? null)}
        onReport={report ? undefined : (listing) => setReport({ listing, sent: false })}
      />
      {report && (
        <ReportPanel
          listing={report.listing}
          sent={report.sent}
          onSent={() => setReport({ ...report, sent: true })}
          onClose={() => {
            closed.current = report.listing
            setReport(undefined)
          }}
        />
      )}
    </div>
  )
}

type DetailsProps = {
  id: number | undefined
  /** Opens the report form. Without it there is no button. */
  onReport?: (listing: FoundListing) => void
}

function Details({ id, onReport }: Readonly<DetailsProps>) {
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
        {onReport && (
          <div className={cardStyles.actions}>
            <Button
              variant="secondary"
              id={reportButtonId(listing)}
              aria-label={t('reportForm.buttonFor', { crop: nameIn(listing.crop, i18n.language) })}
              onClick={() => onReport(listing)}
            >
              {t('reportForm.button')}
            </Button>
          </div>
        )}
      </Card>
      <Card title={t('details.seller')} className={cardStyles.card}>
        <p className={cardStyles.details}>
          <VerifiedBadge verified={listing.sellerVerified} />
          <span>
            {t(listing.sellerVerified ? 'details.verifiedText' : 'details.notVerifiedText')}
          </span>
        </p>
      </Card>
    </>
  )
}
