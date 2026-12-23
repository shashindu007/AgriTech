import { useTranslation } from 'react-i18next'
import { Badge, Card, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Listing } from '../api/queries'
import { ListingActions } from './ListingActions'
import styles from './ListingCard.module.css'

/**
 * One of my listings, with its status and whether the produce is harvested yet (ATC-054), and the
 * buttons to change it (ATC-056).
 */
export function ListingCard({ listing }: Readonly<{ listing: Listing }>) {
  const { t, i18n } = useTranslation('marketplace')
  const language = i18n.language
  const planned = listing.listingKind === 'PLANNED'
  const details = [
    nameIn(listing.variety, language),
    listing.gradeCode && t('listing.gradeCode', { code: listing.gradeCode }),
  ].filter(Boolean)

  const facts = [
    {
      label: planned ? t('listing.expectedQuantity') : t('listing.quantity'),
      value: `${formatQuantity(listing.quantityTotal ?? 0)} ${nameIn(listing.unit, language)}`,
    },
    {
      label: planned ? t('listing.readyDate') : t('listing.harvestDate'),
      value: formatReportDate(listing.readyDate ?? ''),
    },
    { label: t('listing.district'), value: nameIn(listing.district, language) },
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
      <ListingActions listing={listing} />
    </Card>
  )
}
