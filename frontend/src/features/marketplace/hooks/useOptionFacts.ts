import { useTranslation } from 'react-i18next'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { FoundListing, Listing } from '../api/queries'

/** What the farmer added to a listing (ATC-055), as facts for its card. Empty ones are left out. */
export function useOptionFacts(listing: Listing | FoundListing) {
  const { t, i18n } = useTranslation('marketplace')
  const facts: { label: string; value: string }[] = []
  if (listing.minOrderQuantity != null) {
    facts.push({
      label: t('options.smallest'),
      value: `${formatQuantity(listing.minOrderQuantity)} ${nameIn(listing.unit, i18n.language)}`,
    })
  }
  if (listing.deliveryOption) {
    facts.push({ label: t('options.deliveryFact'), value: t(`options.${listing.deliveryOption}`) })
  }
  return facts
}
