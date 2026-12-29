import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert, Button, Chip, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { useQueryClient } from '@tanstack/react-query'
import { offerKeys, useMyOffers, type MyOffers } from '../api/queries'
import { MyOfferCard } from '../components/MyOfferCard'
import { isNoAccess } from '../../../lib/queryProblems'
import offerStyles from '../components/OfferForm.module.css'
import { OFFER_STATUSES, useOffersAddress, type OfferStatus } from '../hooks/useOffersAddress'
import styles from './MyOffersPage.module.css'

type News = 'withdrawn' | 'closed'

/**
 * All offers of the signed-in buyer, by status (ATC-073). The server shows each buyer only their own
 * and checks this on every request. The purchases come when there are orders (ATC-070).
 */
export function MyOffersPage() {
  const { t } = useTranslation('marketplace')
  const { status, page, setStatus, setPage } = useOffersAddress()
  const { data, error, isPlaceholderData, refetch } = useMyOffers(status, page)
  const [news, setNews] = useState<News>()
  const queryClient = useQueryClient()

  /**
   * The offer is not pending any more: it leaves this list at once, so nobody can withdraw it a second
   * time while the list loads again, or when that fails. The reload then brings its new status.
   */
  const done = (happened: News, offerId: number) => {
    queryClient.setQueryData<MyOffers>(offerKeys.list(status, page), (old) =>
      old ? withoutOffer(old, offerId, happened) : old,
    )
    setNews(happened)
  }

  const showStatus = (next: OfferStatus) => {
    setNews(undefined)
    setStatus(next)
  }
  const showPage = (next: number) => {
    setNews(undefined)
    setPage(next)
    window.scrollTo({ top: 0 })
  }

  return (
    <div className={styles.page}>
      <Link to="/market" className={styles.back}>
        {t('page.back')}
      </Link>
      <PageHeader title={t('offers.title')} subtitle={t('offers.intro')} />
      {content()}
    </div>
  )

  function content() {
    if (isNoAccess(error)) {
      return (
        <Alert tone="error" title={t('offers.noAccessTitle')}>
          {t('offers.noAccessText')}
        </Alert>
      )
    }
    const retry = (
      <Button variant="secondary" onClick={() => void refetch()}>
        {t('page.retry')}
      </Button>
    )
    if (error && !data) {
      return (
        <Alert tone="error" title={t('offers.errorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          {retry}
        </Alert>
      )
    }
    if (!data) return <p role="status">{t('page.loading')}</p>

    const count = (each: OfferStatus) =>
      data.counts?.find((item) => item.status === each)?.count ?? 0
    if (!news && OFFER_STATUSES.every((each) => count(each) === 0)) {
      return (
        <EmptyState
          title={t('offers.emptyTitle')}
          text={t('offers.emptyText')}
          action={<Link to="/market">{t('offers.findProduce')}</Link>}
        />
      )
    }
    return (
      <>
        <div className={styles.statuses} role="group" aria-label={t('offers.statusLabel')}>
          {OFFER_STATUSES.map((each) => (
            <Chip key={each} selected={each === status} onClick={() => showStatus(each)}>
              {t('offers.statusCount', { status: t(`offers.status.${each}`), count: count(each) })}
            </Chip>
          ))}
        </div>
        {news && <NewsMessage news={news} />}
        {/* When only a reload fails, the offers stay, but the buyer knows they may be old */}
        {error && (
          <Alert tone="error">
            <p>{t('offers.reloadError')}</p>
            {retry}
          </Alert>
        )}
        {/* The earlier answer is about another status or page */}
        {isPlaceholderData ? <p role="status">{t('page.loading')}</p> : offers(data)}
      </>
    )
  }

  function offers(found: MyOffers) {
    const items = found.items ?? []
    const totalPages = found.totalPages ?? 0
    if (found.totalItems === 0) {
      return <EmptyState title={t(`offers.none.${status}`)} />
    }
    if (items.length === 0) {
      // An old link, or the last offer of the last page was withdrawn
      return (
        <EmptyState
          title={t('search.noPageTitle')}
          action={
            <Button variant="secondary" onClick={() => showPage(0)}>
              {t('search.firstPage')}
            </Button>
          }
        />
      )
    }
    return (
      <div className={styles.offers}>
        <ul className={styles.list} aria-label={t('offers.title')}>
          {items.map((offer) => (
            <li key={offer.id}>
              <MyOfferCard
                offer={offer}
                onStart={() => setNews(undefined)}
                onDone={(happened) => done(happened, offer.id ?? 0)}
              />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={showPage}
          labels={{
            nav: t('offers.pages'),
            previous: t('search.pager.previous'),
            next: t('search.pager.next'),
            status: t('search.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </div>
    )
  }
}

function NewsMessage({ news }: Readonly<{ news: News }>) {
  const { t } = useTranslation('marketplace')
  const box = useRef<HTMLDivElement>(null)
  // The button with the focus is gone, so the message takes it, and a screen reader reads it
  useEffect(() => box.current?.focus(), [])
  return (
    <div ref={box} className={offerStyles.news} tabIndex={-1}>
      <Alert tone={news === 'closed' ? 'warning' : 'success'}>{t(`offers.news.${news}`)}</Alert>
    </div>
  )
}

/** The list without one offer. A withdrawn one is counted as withdrawn until the server says more. */
function withoutOffer(list: MyOffers, offerId: number, happened: News): MyOffers {
  const offer = list.items?.find((each) => each.id === offerId)
  if (!offer) return list
  const from = offer.status
  return {
    ...list,
    items: list.items?.filter((each) => each.id !== offerId),
    totalItems: Math.max((list.totalItems ?? 1) - 1, 0),
    counts: list.counts?.map((each) => {
      if (each.status === from) return { ...each, count: Math.max((each.count ?? 1) - 1, 0) }
      if (happened === 'withdrawn' && each.status === 'WITHDRAWN') {
        return { ...each, count: (each.count ?? 0) + 1 }
      }
      return each
    }),
  }
}
