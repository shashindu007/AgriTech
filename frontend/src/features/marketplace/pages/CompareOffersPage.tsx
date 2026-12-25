import { useTranslation } from 'react-i18next'
import { Link, useParams, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Alert, Button, Card, EmptyState, PageHeader, Select } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { useReceivedOffers, type ReceivedOffers } from '../api/queries'
import { AskingPrice } from '../components/AskingPrice'
import { isNoAccess } from '../components/noAccess'
import { OfferTable } from '../components/OfferTable'
import { OFFER_SORTS, sortOffers, type OfferSort } from '../components/sortOffers'
import styles from './CompareOffersPage.module.css'

/**
 * All open offers on one of the farmer's listings, side by side (ATC-065). The server shows them only
 * to the farmer of the listing, and never says who the buyers are.
 */
export function CompareOffersPage() {
  const { t } = useTranslation('marketplace')
  return (
    <div className={styles.page}>
      <Link to="/market/listings" className={styles.back}>
        {t('compare.back')}
      </Link>
      <PageHeader title={t('compare.title')} subtitle={t('compare.intro')} />
      <Offers listingId={readId(useParams().id ?? null)} />
    </div>
  )
}

function Offers({ listingId }: Readonly<{ listingId: number | undefined }>) {
  const { t } = useTranslation('marketplace')
  const { data, error, refetch } = useReceivedOffers(listingId)

  if (listingId === undefined || (error instanceof ApiError && error.status === 404)) {
    return (
      <Alert tone="warning" title={t('compare.notFoundTitle')}>
        {t('compare.notFoundText')}
      </Alert>
    )
  }
  if (isNoAccess(error)) {
    return (
      <Alert tone="error" title={t('compare.noAccessTitle')}>
        {t('compare.noAccessText')}
      </Alert>
    )
  }
  if (!data && !error) return <p role="status">{t('page.loading')}</p>

  return (
    <>
      {/* When only a reload fails, the offers stay, but the farmer knows they may be old */}
      {error && (
        <div className={styles.error}>
          {data ? (
            <Alert tone="error">{t('compare.reloadError')}</Alert>
          ) : (
            <Alert tone="error" title={t('compare.loadErrorTitle')}>
              {t('page.loadErrorText')}
            </Alert>
          )}
          <Button variant="secondary" onClick={() => void refetch()}>
            {t('page.retry')}
          </Button>
        </div>
      )}
      {data && <Comparison received={data} />}
    </>
  )
}

function Comparison({ received }: Readonly<{ received: ReceivedOffers }>) {
  const { t, i18n } = useTranslation('marketplace')
  // In the page address, so a reload keeps the order
  const [params, setParams] = useSearchParams()
  const sort = OFFER_SORTS.find((order) => order === params.get('sort')) ?? 'TOTAL'
  const { listing = {}, offers = [] } = received
  const unit = nameIn(listing.unit, i18n.language)
  const canSell = listing.status === 'ACTIVE' || listing.status === 'PAUSED'

  return (
    <>
      <Card title={nameIn(listing.crop, i18n.language)} className={styles.listing}>
        <p>
          {t('compare.left', {
            amount: `${formatQuantity(listing.quantityAvailable ?? 0)} ${unit}`,
          })}
        </p>
        <AskingPrice listing={listing} />
      </Card>
      {offers.length === 0 ? (
        <EmptyState title={t('compare.emptyTitle')} text={t('compare.emptyText')} />
      ) : (
        <>
          {!canSell && <Alert tone="warning">{t('compare.notForSale')}</Alert>}
          <Select
            label={t('compare.sort.label')}
            className={styles.sort}
            value={sort}
            onChange={(event) =>
              setParams({ sort: event.target.value as OfferSort }, { replace: true })
            }
          >
            {OFFER_SORTS.map((order) => (
              <option key={order} value={order}>
                {t(`compare.sort.${order}`, { unit })}
              </option>
            ))}
          </Select>
          <Card>
            <p className={styles.count}>
              <PriceKindLabel kind="offer" />
              <span role="status">{t('compare.found', { count: offers.length })}</span>
            </p>
            <OfferTable listing={listing} offers={sortOffers(offers, sort)} />
          </Card>
        </>
      )}
    </>
  )
}
