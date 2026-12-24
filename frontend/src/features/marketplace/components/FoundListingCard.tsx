import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import type { FoundListing } from '../api/queries'
import styles from './ListingCard.module.css'
import { ListingFacts } from './ListingFacts'
import { MakeOffer } from './MakeOffer'

/**
 * A listing in the produce search, as buyers see it (ATC-057), where they can open its details
 * (ATC-059) or make an offer (ATC-063).
 */
export function FoundListingCard({ listing }: Readonly<{ listing: FoundListing }>) {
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
      <ListingFacts listing={listing} />
      <MakeOffer listing={listing} />
    </Card>
  )
}
