import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Card, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Listing } from '../api/queries'
import { useOptionFacts } from '../hooks/useOptionFacts'
import { AskingPrice } from './AskingPrice'
import { ListingPhotos } from './ListingPhotos'
import { soldQuantity } from './soldQuantity'
import { ListingActions } from './ListingActions'
import styles from './ListingCard.module.css'

/**
 * One of my listings, with its status and whether the produce is harvested yet (ATC-054), and the
 * buttons to change it (ATC-056).
 */
export function ListingCard({ listing }: Readonly<{ listing: Listing }>) {
  const { t, i18n } = useTranslation('marketplace')
  const optionFacts = useOptionFacts(listing)
  const language = i18n.language
  const planned = listing.listingKind === 'PLANNED'
  const details = [
    nameIn(listing.variety, language),
    listing.gradeCode && t('listing.gradeCode', { code: listing.gradeCode }),
  ].filter(Boolean)

  /** After a sale (ATC-061): what is left of an open listing, or what was sold of an ended one */
  const quantity = () => {
    const total = listing.quantityTotal ?? 0
    const sold = soldQuantity(listing)
    const unit = nameIn(listing.unit, language)
    if (sold === 0) {
      return {
        label: planned ? t('listing.expectedQuantity') : t('listing.quantity'),
        value: `${formatQuantity(total)} ${unit}`,
      }
    }
    const ended = listing.status === 'CLOSED' || listing.status === 'REMOVED'
    const part = ended ? sold : (listing.quantityAvailable ?? 0)
    return {
      label: ended ? t('listing.sold') : t('listing.left'),
      value: t('listing.partOf', {
        part: formatQuantity(part),
        total: `${formatQuantity(total)} ${unit}`,
      }),
    }
  }

  /** Buyers may take all that is left when it is less than the smallest quantity (ATC-055) */
  const left = listing.quantityAvailable ?? 0
  const open = listing.status !== 'CLOSED' && listing.status !== 'REMOVED'
  const lastPart = open && left > 0 && left < (listing.minOrderQuantity ?? 0)

  const facts = [
    quantity(),
    {
      label: planned ? t('listing.readyDate') : t('listing.harvestDate'),
      value: formatReportDate(listing.readyDate ?? ''),
    },
    { label: t('listing.district'), value: nameIn(listing.district, language) },
    ...optionFacts,
  ]

  return (
    <Card
      title={nameIn(listing.crop, language)}
      action={
        <Badge tone={listing.status === 'ACTIVE' ? 'green' : 'neutral'}>
          {t(`status.${listing.status ?? 'DRAFT'}`)}
        </Badge>
      }
      className={styles.card}
    >
      <p className={styles.details}>
        <Badge tone={planned ? 'alert' : 'green'}>
          {t(`listing.${planned ? 'PLANNED' : 'HARVESTED'}`)}
        </Badge>
        {details.length > 0 && <span>{details.join(' · ')}</span>}
      </p>
      <ListingPhotos crop={nameIn(listing.crop, language)} fileIds={listing.photoIds} />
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
      {lastPart && (
        <p className={styles.details}>
          {t('options.lastPart', {
            quantity: `${formatQuantity(left)} ${nameIn(listing.unit, language)}`,
          })}
        </p>
      )}
      <AskingPrice listing={listing} />
      {(listing.status === 'ACTIVE' || listing.status === 'PAUSED') && (
        <Link
          to={`/market/listings/${String(listing.id)}/offers`}
          className={styles.open}
          aria-label={t('compare.openFor', { crop: nameIn(listing.crop, language) })}
        >
          {t('compare.open')}
        </Link>
      )}
      <ListingActions listing={listing} />
    </Card>
  )
}
