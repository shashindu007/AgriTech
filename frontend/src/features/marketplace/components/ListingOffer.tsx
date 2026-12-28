import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button } from '../../../components/ui'
import type { Offer } from '../api/mutations'
import { offerKeys, useMyOpenOffers, type FoundListing } from '../api/queries'
import { useNow } from '../hooks/useNow'
import styles from './ListingCard.module.css'
import { MakeOffer } from './MakeOffer'
import { MyOffer } from './MyOffer'
import { isNoAccess } from '../../../lib/queryProblems'
import offerStyles from './OfferForm.module.css'
import { isOver } from './offerTime'

/** What just happened to the buyer's offer */
export type OfferNews = 'sent' | 'changed' | 'withdrawn' | 'closed'

/**
 * On the page of a listing: the buyer's own open offer (ATC-064), or the button to make one
 * (ATC-063). A buyer has one open offer on a listing at most. When its time runs out on the open page,
 * both are there (ATC-067).
 */
export function ListingOffer({ listing }: Readonly<{ listing: FoundListing }>) {
  const { t } = useTranslation('marketplace')
  const queryClient = useQueryClient()
  const listingId = listing.id ?? 0
  const { data: offers, error, refetch } = useMyOpenOffers(listingId)
  const now = useNow()
  const [news, setNews] = useState<OfferNews>()
  /** The offer that the buyer is changing or withdrawing now */
  const [started, setStarted] = useState<Offer>()

  /** Shows the server's answer at once, before the list is loaded again */
  const show = (happened: OfferNews, open?: Offer) => {
    queryClient.setQueryData<Offer[]>(offerKeys.mine(listingId), open ? [open] : [])
    setNews(happened)
    setStarted(undefined)
  }

  // Farmers and administrators have no offers. They see what a buyer sees; the server refuses them
  if (error && !isNoAccess(error) && !offers) {
    return (
      <>
        <Alert tone="error">{t('mine.loadError')}</Alert>
        <div className={styles.actions}>
          <Button variant="secondary" onClick={() => void refetch()}>
            {t('page.retry')}
          </Button>
        </div>
      </>
    )
  }
  if (!error && !offers) return <p role="status">{t('page.loading')}</p>

  const openOffer = offers?.[0]
  // When the offer ends while the form is open, the form stays, so nothing typed is lost
  const offer = started && started.id !== openOffer?.id ? started : openOffer
  const start = () => {
    setNews(undefined)
    setStarted(offer)
  }
  const cancel = () => {
    if (offer !== openOffer) setNews('closed')
    setStarted(undefined)
  }
  return (
    <>
      {news && <News news={news} />}
      {offer && (
        <MyOffer
          key={offer.id}
          listing={listing}
          offer={offer}
          now={now}
          onStart={start}
          onCancel={cancel}
          onDone={show}
        />
      )}
      {(!offer || (isOver(offer, now) && !started)) && (
        <MakeOffer listing={listing} onSent={(sent) => show('sent', sent)} />
      )}
    </>
  )
}

function News({ news }: Readonly<{ news: OfferNews }>) {
  const { t } = useTranslation('marketplace')
  const box = useRef<HTMLDivElement>(null)
  // The button with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [])
  return (
    <div ref={box} className={offerStyles.news} tabIndex={-1}>
      <Alert tone={news === 'closed' ? 'warning' : 'success'}>{t(`mine.news.${news}`)}</Alert>
    </div>
  )
}
