import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { Button, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import type { FoundListing } from '../api/queries'
import styles from './ListingCard.module.css'
import { ListingFacts } from './ListingFacts'
import { ListingPhotos } from './ListingPhotos'
import { MakeOffer } from './MakeOffer'
import { reportButtonId } from './reportButtonId'

type FoundListingCardProps = {
  listing: FoundListing
  /** Opens the report form, which is outside the card. Without it there is no button. */
  onReport?: () => void
}

/**
 * A listing in the produce search, as buyers see it (ATC-057), where they can open its details
 * (ATC-059), make an offer (ATC-063) or report it (ATC-062).
 */
export function FoundListingCard({ listing, onReport }: Readonly<FoundListingCardProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const { search } = useLocation()
  const crop = nameIn(listing.crop, i18n.language)

  return (
    <Card
      title={crop}
      className={styles.card}
      action={
        <Link
          to={`/market/listings/${String(listing.id)}`}
          // The details page leads back to the same search
          state={{ marketSearch: search }}
          className={styles.open}
          aria-label={t('details.openFor', { crop })}
        >
          {t('details.open')}
        </Link>
      }
    >
      <ListingPhotos crop={crop} urls={listing.photoUrls?.slice(0, 1)} />
      <ListingFacts listing={listing} />
      <MakeOffer listing={listing} />
      {onReport && (
        <div className={styles.actions}>
          <Button
            variant="secondary"
            id={reportButtonId(listing)}
            aria-label={t('reportForm.buttonFor', { crop })}
            onClick={onReport}
          >
            {t('reportForm.button')}
          </Button>
        </div>
      )}
    </Card>
  )
}
