import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { LazyMapView } from '../../../components/map/LazyMapView'
import { Badge, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { formatPhone } from '../../../lib/phone'
import type { Business, ShopDetails } from '../api/shop'
import styles from './Shop.module.css'

/** Close enough to see the street of the shop */
const STREET_ZOOM = 16

type ShopCardProps = {
  /** Undefined while an administrator still has to approve the business */
  business: Business | undefined
  shop: ShopDetails
  children?: ReactNode
}

/**
 * The shop of a dealer as farmers see it (ATC-077). The dealer sees the same card, so there is no
 * surprise about what is public.
 */
export function ShopCard({ business, shop, children }: Readonly<ShopCardProps>) {
  const { t, i18n } = useTranslation('inputshop')
  const name = business?.name ?? t('shop.noName')
  const place = shop.location

  return (
    <Card
      title={name}
      className={styles.card}
      action={business && <Badge tone="green">{t('shop.verified')}</Badge>}
    >
      {shop.description && <p className={styles.description}>{shop.description}</p>}
      <dl className={styles.facts}>
        <div>
          <dt>{t('shop.address')}</dt>
          <dd>
            {shop.address}
            {business && <span className={styles.district}>{districtLine(business)}</span>}
          </dd>
        </div>
        <div>
          <dt>{t('shop.phone')}</dt>
          <dd>
            <a href={`tel:${shop.phone}`} className={styles.phone}>
              {formatPhone(shop.phone)}
            </a>
          </dd>
        </div>
        {shop.openingHours && (
          <div>
            <dt>{t('shop.openingHours')}</dt>
            <dd>{shop.openingHours}</dd>
          </div>
        )}
      </dl>
      {place && (
        <LazyMapView
          label={t('shop.mapLabel', { name })}
          center={{ lat: place.latitude, lng: place.longitude }}
          zoom={STREET_ZOOM}
          pin={{ lat: place.latitude, lng: place.longitude }}
        />
      )}
      {children}
    </Card>
  )

  function districtLine({ district }: Business) {
    return t('shop.district', { district: nameIn(district, i18n.language) })
  }
}
