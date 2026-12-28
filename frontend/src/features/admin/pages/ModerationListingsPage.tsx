import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { SearchForm } from '../../../components/form'
import { Alert, Chip, PageHeader } from '../../../components/ui'
import {
  LISTING_STATUSES,
  useModeratedListings,
  type ListingStatus,
} from '../api/moderationQueries'
import { ModeratedListingCard } from '../components/ModeratedListingCard'
import { ModerationList } from '../components/ModerationList'
import styles from '../components/Verification.module.css'
import { useModerationNotice } from '../hooks/useModerationNotice'

/** The server refuses a longer text */
const MAX_SEARCH = 100

type Address = { status: ListingStatus; text: string; page?: number }

function addressOf({ status, text, page = 0 }: Address) {
  const next = new URLSearchParams({ status })
  if (text) next.set('q', text)
  if (page > 0) next.set('page', String(page + 1))
  return `?${next}`
}

/**
 * Administrators look through the listings of all farmers and hide or remove one, also when nobody
 * reported it (ATC-093). The status, the search and the page are kept in the address.
 */
export function ModerationListingsPage() {
  const { t } = useTranslation(['admin', 'marketplace'])
  const [params, setParams] = useSearchParams()
  const status = LISTING_STATUSES.find((known) => known === params.get('status')) ?? 'ACTIVE'
  const text = (params.get('q') ?? '').trim().slice(0, MAX_SEARCH)
  const pageParam = params.get('page') ?? ''
  const page = /^[1-9]\d{0,4}$/.test(pageParam) ? Number(pageParam) - 1 : 0
  const { notice, clearNotice, saving, onModerate } = useModerationNotice()

  const show = (next: Address) => {
    clearNotice()
    setParams(addressOf(next))
  }

  return (
    <div className={styles.page}>
      <PageHeader
        title={t('moderation.listings.title')}
        subtitle={t('moderation.listings.intro')}
      />
      <SearchForm
        label={t('moderation.listings.search')}
        button={t('moderation.listings.searchButton')}
        maxLength={MAX_SEARCH}
        text={text}
        onSearch={(next) => show({ status, text: next })}
      />
      <div className={styles.chips} role="group" aria-label={t('moderation.field.status')}>
        {LISTING_STATUSES.map((value) => (
          <Chip
            key={value}
            selected={value === status}
            onClick={() => show({ status: value, text })}
          >
            {t(`status.${value}`, { ns: 'marketplace' })}
          </Chip>
        ))}
      </div>
      {notice && <Alert tone={notice.tone}>{notice.text}</Alert>}
      <ModerationList
        query={useModeratedListings(status, text, page)}
        page={page}
        addressOf={(next) => addressOf({ status, text, page: next })}
        onPage={(next) => setParams(addressOf({ status, text, page: next }))}
        empty={t('moderation.listings.empty')}
        itemKey={(item) => item.listing?.id ?? 0}
      >
        {(item) => <ModeratedListingCard item={item} saving={saving} onModerate={onModerate} />}
      </ModerationList>
    </div>
  )
}
