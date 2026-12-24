import { useTranslation } from 'react-i18next'
import { Badge, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { FoundListing } from '../api/queries'
import { useOptionFacts } from '../hooks/useOptionFacts'
import { AskingPrice } from './AskingPrice'
import styles from './ListingCard.module.css'

/**
 * What a buyer may know about a listing: in the produce search (ATC-057) and on its own page
 * (ATC-059). The place is only the district.
 */
export function ListingFacts({ listing }: Readonly<{ listing: FoundListing }>) {
  const { t, i18n } = useTranslation('marketplace')
  const optionFacts = useOptionFacts(listing)
  const language = i18n.language
  const planned = listing.listingKind === 'PLANNED'
  const details = [
    nameIn(listing.variety, language),
    listing.gradeCode && t('listing.gradeCode', { code: listing.gradeCode }),
  ].filter(Boolean)

  const facts = [
    {
      label: planned ? t('listing.expectedQuantity') : t('search.available'),
      value: `${formatQuantity(listing.quantityAvailable ?? 0)} ${nameIn(listing.unit, language)}`,
    },
    {
      label: planned ? t('listing.readyDate') : t('listing.harvestDate'),
      value: formatReportDate(listing.readyDate ?? ''),
    },
    { label: t('listing.district'), value: nameIn(listing.district, language) },
    ...optionFacts,
  ]

  return (
    <>
      <p className={styles.details}>
        <Badge tone={planned ? 'alert' : 'green'}>
          {t(`listing.${planned ? 'PLANNED' : 'HARVESTED'}`)}
        </Badge>
        {details.length > 0 && <span>{details.join(' · ')}</span>}
      </p>
      <Tile>
        <dl className={styles.facts}>
          {facts.map((fact) => (
            <div key={fact.label}>
              <dt>{fact.label}</dt>
              <dd>{fact.value}</dd>
            </div>
          ))}
        </dl>
      </Tile>
      <AskingPrice listing={listing} />
    </>
  )
}
