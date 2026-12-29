import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
import { Alert, Button, Card, EmptyState, PageHeader, Select } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { OfferAnswer } from '../api/mutations'
import { useReceivedOffers, type ReceivedOffer, type ReceivedOffers } from '../api/queries'
import { AnswerOffer, type AnswerNews } from '../components/AnswerOffer'
import { AskingPrice } from '../components/AskingPrice'
import { isNoAccess } from '../../../lib/queryProblems'
import { OfferTable } from '../components/OfferTable'
import { isOver } from '../components/offerTime'
import { OFFER_SORTS, sortOffers, type OfferSort } from '../components/sortOffers'
import { useNow } from '../hooks/useNow'
import styles from './CompareOffersPage.module.css'

/**
 * All open offers on one of the farmer's listings, side by side (ATC-065), to accept or reject them
 * (ATC-066). The server shows them only to the farmer of the listing, and never says who the buyers
 * are.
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
  /** The offer the farmer is answering now, as it was in the table */
  const [step, setStep] = useState<{ offer: ReceivedOffer; answer: OfferAnswer }>()
  /** The step the farmer went back from */
  const [cancelled, setCancelled] = useState<typeof step>()
  const [news, setNews] = useState<{
    happened: AnswerNews
    offer: ReceivedOffer
    orderId?: number | null
  }>()
  const now = useNow()
  const { listing = {}, offers = [] } = received
  const unit = nameIn(listing.unit, i18n.language)
  const canSell = listing.status === 'ACTIVE' || listing.status === 'PAUSED'

  if (step) {
    return (
      <AnswerOffer
        listing={listing}
        offer={step.offer}
        answer={step.answer}
        onDone={(happened, orderId) => {
          setNews({ happened, offer: step.offer, orderId })
          setCancelled(undefined)
          setStep(undefined)
        }}
        onCancel={() => {
          setCancelled(step)
          setStep(undefined)
        }}
      />
    )
  }

  return (
    <>
      {news && (
        <News
          happened={news.happened}
          number={news.offer.number}
          orderId={news.orderId}
          quantity={`${formatQuantity(news.offer.quantity ?? 0)} ${unit}`}
        />
      )}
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
              <span role="status">
                {t('compare.found', {
                  count: offers.filter((offer) => !isOver(offer, now)).length,
                })}
              </span>
            </p>
            <OfferTable
              listing={listing}
              offers={sortOffers(offers, sort)}
              now={now}
              onAnswer={(offer, answer) => {
                setNews(undefined)
                setStep({ offer, answer })
              }}
              focused={cancelled && { offerId: cancelled.offer.id, answer: cancelled.answer }}
            />
          </Card>
        </>
      )}
    </>
  )
}

type NewsProps = {
  happened: AnswerNews
  number: number | undefined
  quantity: string
  /** The order that was created, when the offer was accepted */
  orderId?: number | null
}

function News({ happened, number, quantity, orderId }: Readonly<NewsProps>) {
  const { t } = useTranslation('marketplace')
  const box = useRef<HTMLDivElement>(null)
  // The button with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [])
  const saved = happened === 'accepted' || happened === 'rejected'
  return (
    <div ref={box} className={styles.news} tabIndex={-1}>
      <Alert tone={saved ? 'success' : 'warning'}>
        <p>{t(`answer.news.${happened}`, { number, quantity })}</p>
        {orderId && (
          <Link to={`/market/orders/${String(orderId)}`} className={styles.back}>
            {t('orders.open')}
          </Link>
        )}
      </Alert>
    </div>
  )
}
