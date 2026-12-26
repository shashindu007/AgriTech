import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Chip, PageHeader } from '../../../components/ui'
import {
  useHandledActions,
  useModerate,
  useModerationCounts,
  useReportCases,
  useSuspendedUsers,
  type Moderation,
} from '../api/moderationQueries'
import { HandledActionCard, SuspendedUserCard } from '../components/HandledCards'
import { ModerationList } from '../components/ModerationList'
import { ReportCaseCard } from '../components/ReportCaseCard'
import styles from '../components/Verification.module.css'

const TABS = ['OPEN', 'HANDLED', 'SUSPENDED'] as const
type Tab = (typeof TABS)[number]
type Notice = { tone: 'success' | 'error' | 'warning'; text: string }
type TabProps = {
  page: number
  addressOf: (page: number) => string
  onPage: (page: number) => void
  saving: boolean
  onModerate: (moderation: Moderation) => void
}

/**
 * Administrators review reported listings and users and act on them (ATC-092). The tab and page are
 * kept in the address, so a reload stays at the same place.
 */
export function ReportsPage() {
  const { t } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((known) => known === params.get('tab')) ?? 'OPEN'
  const pageParam = params.get('page') ?? ''
  const page = /^[1-9]\d{0,4}$/.test(pageParam) ? Number(pageParam) - 1 : 0
  const waiting = useModerationCounts().data?.openCases ?? 0
  const moderate = useModerate()
  const [notice, setNotice] = useState<Notice | null>(null)

  const addressOf = (nextTab: Tab, nextPage = 0) => {
    const next = new URLSearchParams({ tab: nextTab })
    if (nextPage > 0) next.set('page', String(nextPage + 1))
    return `?${next}`
  }

  const onModerate = (moderation: Moderation) => {
    setNotice(null)
    moderate.mutate(moderation, {
      onSuccess: () =>
        setNotice({ tone: 'success', text: t(`moderation.saved.${moderation.action}`) }),
      onError: (error) => {
        const changed = error instanceof ApiError && [404, 409].includes(error.status)
        setNotice(
          changed
            ? { tone: 'warning', text: t('moderation.stale') }
            : { tone: 'error', text: t('moderation.failed') },
        )
      },
    })
  }

  const List = { OPEN: OpenCases, HANDLED: HandledActions, SUSPENDED: SuspendedUsers }[tab]

  return (
    <div className={styles.page}>
      <PageHeader title={t('moderation.title')} subtitle={t('moderation.intro')} />
      <div className={styles.chips} role="group" aria-label={t('moderation.tabLabel')}>
        {TABS.map((value) => (
          <Chip
            key={value}
            selected={value === tab}
            onClick={() => {
              setNotice(null)
              setParams(addressOf(value))
            }}
          >
            {t(`moderation.tab.${value}`)}
            {value === 'OPEN' && waiting > 0 ? ` (${waiting})` : ''}
          </Chip>
        ))}
      </div>
      {notice && <Alert tone={notice.tone}>{notice.text}</Alert>}
      <List
        page={page}
        addressOf={(next) => addressOf(tab, next)}
        onPage={(next) => setParams(addressOf(tab, next))}
        saving={moderate.isPending}
        onModerate={onModerate}
      />
    </div>
  )
}

function OpenCases({ saving, onModerate, ...list }: Readonly<TabProps>) {
  const { t } = useTranslation('admin')
  return (
    <ModerationList
      {...list}
      query={useReportCases(list.page)}
      empty={t('moderation.empty.OPEN')}
      itemKey={(item) => item.reportId ?? 0}
    >
      {(item) => <ReportCaseCard item={item} saving={saving} onModerate={onModerate} />}
    </ModerationList>
  )
}

function HandledActions({ saving, onModerate, ...list }: Readonly<TabProps>) {
  const { t } = useTranslation('admin')
  return (
    <ModerationList
      {...list}
      query={useHandledActions(list.page)}
      empty={t('moderation.empty.HANDLED')}
      itemKey={(item) => item.id ?? 0}
    >
      {(item) => <HandledActionCard item={item} saving={saving} onModerate={onModerate} />}
    </ModerationList>
  )
}

function SuspendedUsers({ saving, onModerate, ...list }: Readonly<TabProps>) {
  const { t } = useTranslation('admin')
  return (
    <ModerationList
      {...list}
      query={useSuspendedUsers(list.page)}
      empty={t('moderation.empty.SUSPENDED')}
      itemKey={(item) => item.user?.id ?? 0}
    >
      {(item) => <SuspendedUserCard item={item} saving={saving} onModerate={onModerate} />}
    </ModerationList>
  )
}
