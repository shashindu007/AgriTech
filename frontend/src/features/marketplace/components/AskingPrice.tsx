import { useTranslation } from 'react-i18next'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { FoundListing, Listing } from '../api/queries'
import styles from './ListingCard.module.css'

/**
 * What the farmer asks for one unit (ATC-055), with the label that keeps it apart from a reference
 * price. Nothing is shown when the farmer gave no price.
 */
export function AskingPrice({ listing }: Readonly<{ listing: Listing | FoundListing }>) {
  const { t, i18n } = useTranslation('marketplace')
  if (listing.askingPricePerUnit == null) return null
  return (
    <p className={styles.price}>
      <PriceKindLabel kind="asking" />
      <span className={styles.amount}>{formatRupees(listing.askingPricePerUnit)}</span>
      <span>{t('options.forOne', { unit: nameIn(listing.unit, i18n.language) })}</span>
    </p>
  )
}
