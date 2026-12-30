import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Photo } from '../../../components/files'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Badge, Button, Card, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn } from '../../../lib/names'
import { isNoAccess } from '../../../lib/queryProblems'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { useSupply, type SupplyDetails } from '../api/supplies'
import { OrderSupply } from '../components/OrderSupply'
import styles from '../components/Products.module.css'
import { SafetyNotice } from '../components/SafetyNotice'
import { ShopCard } from '../components/ShopCard'
import { StockBadge, SupplyFacts, SupplyKind } from '../components/SupplyFacts'

/** One product with a safety notice and the shop that sells it (ATC-081). Farmers order it here (ATC-082). */
export function SupplyPage() {
  const { t } = useTranslation('inputshop')
  // Set by the link in the search (SupplyCard); empty for a shared link
  const state = useLocation().state as { supplySearch?: string } | null
  // The browser keeps the place in the long list of supplies, so start at the top
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [])

  return (
    <div className={styles.page}>
      <Link to={{ pathname: '/supplies', search: state?.supplySearch }} className={styles.shopLink}>
        {t('supply.back')}
      </Link>
      <Details id={readId(useParams().id ?? null)} />
    </div>
  )
}

function Details({ id }: Readonly<{ id: number | undefined }>) {
  const { t } = useTranslation('inputshop')
  const found = useSupply(id)
  // An administrator sees the product too, but orders nothing
  const isFarmer = hasAnyRole(
    useSessionStore((session) => session.user),
    ['FARMER'],
  )
  const { data, error } = found

  // Also after a reload: the dealer or an administrator can take a product away
  if (id === undefined || (error instanceof ApiError && error.status === 404)) {
    return (
      <Alert title={t('supply.notFoundTitle')}>
        <p>{t('supply.notFoundText')}</p>
      </Alert>
    )
  }
  if (error && (!data || isNoAccess(error))) {
    return (
      <Alert tone="error" title={t('supply.loadErrorTitle')}>
        <p>{t('page.loadErrorText')}</p>
        <Button variant="secondary" onClick={() => void found.refetch()}>
          {t('page.retry')}
        </Button>
      </Alert>
    )
  }
  if (!data?.product) return <p role="status">{t('supply.loading')}</p>

  const { product, photoUrls = [] } = data
  const name = product.name ?? ''
  return (
    <>
      <PageHeader title={name} />
      <OldDataNotice queries={[found]} />
      <SafetyNotice />
      <Card
        title={t('supply.about')}
        action={<StockBadge product={product} />}
        className={styles.card}
      >
        <SupplyKind product={product} />
        {photoUrls.length > 0 && (
          <ul className={styles.photos}>
            {photoUrls.map((url, index) => (
              <li key={url}>
                <Photo src={url} alt={t('supply.photoAlt', { number: index + 1, name })} />
              </li>
            ))}
          </ul>
        )}
        <SupplyFacts product={product} />
        <p className={styles.description}>{product.description}</p>
      </Card>
      {isFarmer && <OrderSupply key={product.id} product={product} />}
      <Seller details={data} />
    </>
  )
}

/** Who sells it and where. A dealer without a saved shop has only a name and a district. */
function Seller({ details: { product, shop } }: Readonly<{ details: SupplyDetails }>) {
  const { t, i18n } = useTranslation('inputshop')
  const { businessName, district } = product?.dealer ?? {}
  if (shop) return <ShopCard business={{ name: businessName, district }} shop={shop} />
  return (
    <Card
      title={businessName}
      action={<Badge tone="green">{t('shop.verified')}</Badge>}
      className={styles.card}
    >
      <p className={styles.text}>
        {t('shop.district', { district: nameIn(district, i18n.language) })}
      </p>
      <p className={styles.text}>{t('supply.noShop')}</p>
    </Card>
  )
}
