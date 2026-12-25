import { useTranslation } from 'react-i18next'
import { Badge, Button, Card, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { FoundListing } from '../api/queries'
import { useOptionFacts } from '../hooks/useOptionFacts'
import { AskingPrice } from './AskingPrice'
import styles from './ListingCard.module.css'
import { MakeOffer } from './MakeOffer'
import { reportButtonId } from './reportButtonId'

type FoundListingCardProps = {
  listing: FoundListing
  /** Opens the report form, which is outside the card. Without it there is no button. */
  onReport?: () => void
}

/**
 * A listing in the produce search, as buyers see it (ATC-057), where they can make an offer (ATC-063)
 * or report it (ATC-062). The place is only the district.
 */
export function FoundListingCard({ listing, onReport }: Readonly<FoundListingCardProps>) {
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
    <Card title={nameIn(listing.crop, language)} className={styles.card}>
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
      <MakeOffer listing={listing} />
      {onReport && (
        <div className={styles.actions}>
          <Button
            variant="secondary"
            id={reportButtonId(listing)}
            aria-label={t('reportForm.buttonFor', { crop: nameIn(listing.crop, language) })}
            onClick={onReport}
          >
            {t('reportForm.button')}
          </Button>
        </div>
      )}
    </Card>
  )
}
