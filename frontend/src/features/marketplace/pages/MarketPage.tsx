import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { useListingSearch } from '../api/queries'
import { FoundListingCard } from '../components/FoundListingCard'
import { MAX_SEARCH, SearchForm } from '../components/SearchForm'
import styles from './MarketPage.module.css'

/**
 * Market (ATC-057): buyers search the active listings by crop and variety. The text and the page
 * are kept in the page address (/market?q=beans&page=2), so a reload, a shared link and the back
 * button show the same results. The server checks the role on every request.
 */
export function MarketPage() {
  const { t } = useTranslation('marketplace')
  const [params, setParams] = useSearchParams()
  const text = (params.get('q') ?? '').trim().slice(0, MAX_SEARCH)
  const page = pageOf(params.get('page'))
  const search = useListingSearch(text, page)

  const show = (nextText: string, nextPage = 0) => {
    const next = new URLSearchParams()
    if (nextText) next.set('q', nextText)
    if (nextPage > 0) next.set('page', String(nextPage + 1))
    setParams(next)
    window.scrollTo({ top: 0 })
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('search.title')} subtitle={t('search.intro')} />
      <Link to="/market/listings" className={styles.link}>
        {t('search.myListings')}
      </Link>
      <Card>
        <SearchForm text={text} onSearch={show} />
      </Card>
      {/* When only a reload fails, the list stays, but the buyer knows it may be old */}
      {search.data && search.error && !isNoAccess(search.error) && (
        <SearchError error={search.error} hasOldList onRetry={() => void search.refetch()} />
      )}
      {results()}
    </div>
  )

  function results() {
    const { data, error } = search
    if (error && (!data || isNoAccess(error))) {
      return <SearchError error={error} onRetry={() => void search.refetch()} />
    }
    if (!data) return <p role="status">{t('page.loading')}</p>

    const items = data.items ?? []
    const total = data.totalItems ?? 0
    const totalPages = data.totalPages ?? 0
    if (total === 0) {
      return text ? (
        <EmptyState
          title={t('search.noMatchTitle', { text })}
          text={t('search.noMatchText')}
          action={
            <Button variant="secondary" onClick={() => show('')}>
              {t('search.showAll')}
            </Button>
          }
        />
      ) : (
        <EmptyState title={t('search.emptyTitle')} text={t('search.emptyText')} />
      )
    }
    if (items.length === 0) {
      // An old link to a page that is not there any more
      return (
        <EmptyState
          title={t('search.noPageTitle')}
          action={
            <Button variant="secondary" onClick={() => show(text)}>
              {t('search.firstPage')}
            </Button>
          }
        />
      )
    }
    return (
      <div className={styles.results} aria-busy={search.isPlaceholderData}>
        <p role="status" className={styles.count}>
          {t('search.found', { count: total })}
        </p>
        <ul className={styles.list} aria-label={t('search.results')}>
          {items.map((listing) => (
            <li key={listing.id}>
              <FoundListingCard listing={listing} />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={(next) => show(text, next)}
          labels={{
            nav: t('search.pager.label'),
            previous: t('search.pager.previous'),
            next: t('search.pager.next'),
            status: t('search.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </div>
    )
  }
}

/** The page of the address counts from 1, the server from 0. Anything else is the first page. */
function pageOf(value: string | null) {
  return value && /^[1-9]\d{0,5}$/.test(value) ? Number(value) - 1 : 0
}

function isNoAccess(error: Error) {
  return error instanceof ApiError && (error.status === 401 || error.status === 403)
}

type SearchErrorProps = {
  error: Error
  /** An earlier list is still on screen */
  hasOldList?: boolean
  onRetry: () => void
}

function SearchError({ error, hasOldList = false, onRetry }: Readonly<SearchErrorProps>) {
  const { t } = useTranslation('marketplace')
  if (isNoAccess(error)) {
    return (
      <Alert tone="error" title={t('search.noAccessTitle')}>
        {t('search.noAccessText')}
      </Alert>
    )
  }
  return (
    <div className={styles.error}>
      {hasOldList ? (
        <Alert tone="error">{t('search.reloadError')}</Alert>
      ) : (
        <Alert tone="error" title={t('search.errorTitle')}>
          {t('page.loadErrorText')}
        </Alert>
      )}
      <Button variant="secondary" onClick={onRetry}>
        {t('page.retry')}
      </Button>
    </div>
  )
}
