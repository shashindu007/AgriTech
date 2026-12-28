import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Navigate, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Chip, EmptyState, PageHeader, Pager } from '../../../components/ui'
import {
  VerificationRules,
  type VerifiedRole,
} from '../../../components/verification/VerificationRules'
import { nameIn } from '../../../lib/names'
import { useAdminDistricts } from '../api/queries'
import {
  useDecideVerification,
  useVerificationCounts,
  useVerifications,
  type Decision,
  type VerificationStatus,
  type VerificationType,
} from '../api/verificationQueries'
import styles from '../components/Verification.module.css'
import { VerificationCard } from '../components/VerificationCard'

const TYPES: VerificationType[] = ['DEALER_OFFICER', 'FARMER', 'BUYER']
const STATUSES: VerificationStatus[] = ['PENDING', 'APPROVED']
const RULES: Record<VerificationType, VerifiedRole[]> = {
  DEALER_OFFICER: ['DEALER', 'OFFICER'],
  FARMER: ['FARMER'],
  BUYER: ['BUYER'],
}

type Notice = { tone: 'success' | 'error' | 'warning'; text: string }

/**
 * Administrators verify dealers, officers, farmers and buyers, and remove badges (ATC-090, ATC-091). The tab
 * and page are kept in the address, so a reload stays at the same place.
 */
export function VerificationPage() {
  const { t, i18n } = useTranslation('admin')
  const [params, setParams] = useSearchParams()
  const type = TYPES.find((known) => known === params.get('type')) ?? 'DEALER_OFFICER'
  const status = STATUSES.find((known) => known === params.get('status')) ?? 'PENDING'
  const pageParam = params.get('page') ?? ''
  const page = /^[1-9]\d{0,4}$/.test(pageParam) ? Number(pageParam) - 1 : 0

  const list = useVerifications(type, status, page)
  const counts = useVerificationCounts()
  const districts = useAdminDistricts()
  const decide = useDecideVerification()
  const [notice, setNotice] = useState<Notice | null>(null)

  const address = (nextType: VerificationType, nextStatus: VerificationStatus, nextPage = 0) => {
    const next = new URLSearchParams({ type: nextType, status: nextStatus })
    if (nextPage > 0) next.set('page', String(nextPage + 1))
    return next
  }
  const show = (nextType: VerificationType, nextStatus: VerificationStatus, nextPage = 0) =>
    setParams(address(nextType, nextStatus, nextPage))
  const open = (nextType: VerificationType, nextStatus: VerificationStatus) => {
    setNotice(null)
    show(nextType, nextStatus)
  }

  const waiting: Record<VerificationType, number | undefined> = {
    DEALER_OFFICER: counts.data?.dealersAndOfficers,
    FARMER: counts.data?.farmers,
    BUYER: counts.data?.buyers,
  }
  const items = list.data?.items ?? []
  const totalPages = list.data?.totalPages ?? 0

  const districtName = (id: number | undefined) =>
    nameIn(
      districts.data?.find((district) => district.id === id),
      i18n.language,
    )

  const onDecide = (decision: Decision, name: string) => {
    setNotice(null)
    decide.mutate(decision, {
      onSuccess: () => {
        setNotice({ tone: 'success', text: t(`verification.done.${decision.action}`, { name }) })
      },
      onError: (error) => {
        const changed = error instanceof ApiError && [404, 409].includes(error.status)
        setNotice(
          changed
            ? { tone: 'warning', text: t('verification.stale') }
            : { tone: 'error', text: t('verification.failed') },
        )
      },
    })
  }

  const results = () => {
    // The earlier answer is about another tab or page
    if (list.isPending || list.isPlaceholderData)
      return <p role="status">{t('verification.loading')}</p>
    if (list.isError) {
      return (
        <Alert tone="error">
          {t('verification.loadError')}{' '}
          <Button variant="secondary" onClick={() => void list.refetch()}>
            {t('verification.tryAgain')}
          </Button>
        </Alert>
      )
    }
    // This page is gone, for example after its last request was decided: show the last one there is
    if (items.length === 0 && page > 0) {
      const lastPage = Math.max(Math.min(totalPages, page) - 1, 0)
      return <Navigate replace to={{ search: `?${address(type, status, lastPage)}` }} />
    }
    if (items.length === 0) return <EmptyState title={t(`verification.empty.${status}`)} />

    return (
      <>
        <ul className={styles.list} aria-label={t('verification.list')}>
          {items.map((item) => (
            <li key={item.id}>
              <VerificationCard
                item={item}
                status={status}
                district={districtName(item.districtId)}
                saving={decide.isPending}
                onDecide={(decision) => onDecide(decision, item.fullName ?? '')}
              />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={(next) => {
            show(type, status, next)
            window.scrollTo({ top: 0 })
          }}
          labels={{
            nav: t('verification.pages'),
            previous: t('dataStatus.pager.previous'),
            next: t('dataStatus.pager.next'),
            status: t('dataStatus.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </>
    )
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('verification.title')} subtitle={t('verification.intro')} />
      <div className={styles.chips} role="group" aria-label={t('verification.typeLabel')}>
        {TYPES.map((value) => (
          <Chip key={value} selected={value === type} onClick={() => open(value, status)}>
            {t(`verification.type.${value}`)}
            {waiting[value] ? ` (${waiting[value]})` : ''}
          </Chip>
        ))}
      </div>
      <div className={styles.chips} role="group" aria-label={t('verification.statusLabel')}>
        {STATUSES.map((value) => (
          <Chip key={value} selected={value === status} onClick={() => open(type, value)}>
            {t(`verification.status.${value}`)}
          </Chip>
        ))}
      </div>
      <VerificationRules roles={RULES[type]} />
      {notice && <Alert tone={notice.tone}>{notice.text}</Alert>}
      {results()}
    </div>
  )
}
