import { useEffect, useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, EmptyState, PageHeader, Pager, Select } from '../../../components/ui'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { useListingSearch, type FoundListing } from '../api/queries'
import { FoundListingCard } from '../components/FoundListingCard'
import { ListingFilterPanel } from '../components/ListingFilterPanel'
import { reportButtonId } from '../components/reportButtonId'
import { ReportPanel } from '../components/ReportPanel'
import { SearchForm } from '../components/SearchForm'
import { LISTING_SORTS, useMarketAddress, type ListingSort } from '../hooks/useMarketAddress'
import styles from './MarketPage.module.css'

/**
 * Market: buyers search the active listings by crop and variety (ATC-057), and filter and sort them
 * (ATC-058). All of it is kept in the page address, so a reload, a shared link and the back button
 * show the same results. The server checks the role on every request. They can also report a listing
 * (ATC-062): the open form belongs to the page, because a listing can leave the results at any time.
 */
export function MarketPage() {
  const { t } = useTranslation('marketplace')
  const address = useMarketAddress()
  const { text, filters, sort, page } = address
  const search = useListingSearch(text, filters, sort, page)
  const isFarmer = useSessionStore((state) => hasAnyRole(state.user, ['FARMER']))

  const [report, setReport] = useState<{ listing: FoundListing; sent: boolean }>()
  const closed = useRef<FoundListing>(undefined)
  // The form is gone, so a keyboard user goes on from the button that opened it
  useEffect(() => {
    if (report || !closed.current) return
    document.getElementById(reportButtonId(closed.current))?.focus()
    closed.current = undefined
  }, [report])

  const showPage = (next: number) => {
    address.setPage(next)
    window.scrollTo({ top: 0 })
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('search.title')} subtitle={t('search.intro')} />
      {isFarmer && (
        <Link to="/market/listings" className={styles.link}>
          {t('search.myListings')}
        </Link>
      )}
      <Card>
        <SearchForm text={text} onSearch={address.setText} />
        <ListingFilterPanel
          filters={filters}
          onChange={address.setFilter}
          onClear={address.clearFilters}
        />
      </Card>
      <Select
        label={t('sort.label')}
        className={styles.sort}
        value={sort}
        onChange={(event) => address.setSort(event.target.value as ListingSort)}
      >
        {LISTING_SORTS.map((order) => (
          <option key={order} value={order}>
            {t(`sort.${order}`)}
          </option>
        ))}
      </Select>
      {/* When only a reload fails, the list stays, but the buyer knows it may be old */}
      {search.data && search.error && !isNoAccess(search.error) && (
        <SearchError error={search.error} hasOldList onRetry={() => void search.refetch()} />
      )}
      {report && (
        <ReportPanel
          key={report.listing.id}
          listing={report.listing}
          sent={report.sent}
          onSent={() => setReport({ ...report, sent: true })}
          onClose={() => {
            closed.current = report.listing
            setReport(undefined)
          }}
        />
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
    if (total === 0 && Object.keys(filters).length > 0) {
      return (
        <EmptyState
          title={text ? t('filters.noMatchTextTitle', { text }) : t('filters.noMatchTitle')}
          text={t('filters.noMatchText')}
          action={
            <Button variant="secondary" onClick={address.clearFilters}>
              {t('filters.clear')}
            </Button>
          }
        />
      )
    }
    if (total === 0) {
      return text ? (
        <EmptyState
          title={t('search.noMatchTitle', { text })}
          text={t('search.noMatchText')}
          action={
            <Button variant="secondary" onClick={() => address.setText('')}>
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
            <Button variant="secondary" onClick={() => showPage(0)}>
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
              <FoundListingCard
                listing={listing}
                // One form at a time: a second one would replace the text of the first
                onReport={
                  report && !report.sent ? undefined : () => setReport({ listing, sent: false })
                }
              />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={showPage}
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
