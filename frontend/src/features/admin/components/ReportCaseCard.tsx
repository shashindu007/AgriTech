import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import type { Moderation, ReportCase, ReportDecision } from '../api/moderationQueries'
import { listingName } from './listingName'
import { ModerationForm } from './ModerationForm'
import { ReportDetails } from './ReportDetails'
import styles from './Verification.module.css'

type ReportCaseCardProps = {
  item: ReportCase
  saving: boolean
  onModerate: (moderation: Moderation) => void
}

/** All open reports about one listing or user, with the decisions that are possible. */
export function ReportCaseCard({ item, saving, onModerate }: Readonly<ReportCaseCardProps>) {
  const { t, i18n } = useTranslation(['admin', 'marketplace'])
  const [step, setStep] = useState<ReportDecision | null>(null)
  const { user, listing, reports = [], reportCount = 0 } = item
  const aboutListing = item.targetType === 'LISTING'
  const name = aboutListing && listing ? listingName(listing, i18n.language) : user?.fullName
  const hidden = reportCount - reports.length

  const decisions: ReportDecision[] = [
    'DISMISS',
    'WARN',
    ...(item.canHideListing ? (['HIDE_LISTING'] as const) : []),
    ...(item.canRemoveListing ? (['REMOVE_LISTING'] as const) : []),
    ...(item.canSuspend ? (['SUSPEND_USER'] as const) : []),
  ]

  return (
    <Card
      title={name ?? ''}
      action={<Badge>{t(aboutListing ? 'moderation.aListing' : 'moderation.aUser')}</Badge>}
    >
      <p className={styles.text}>
        {t('moderation.reports', { count: reportCount })}
        {' · '}
        {t('moderation.since', { date: formatUpdatedAt(item.firstReportedAt ?? '') })}
      </p>
      <ul className={styles.list} aria-label={t('moderation.reportList')}>
        {reports.map((report) => (
          <li key={report.id}>
            <p className={styles.question}>
              {t(`reportForm.${report.reason ?? 'OTHER'}`, { ns: 'marketplace' })}
            </p>
            {report.details && <p className={styles.text}>{report.details}</p>}
            <p className={styles.text}>
              {t('moderation.reportedBy', {
                name: report.reporterName,
                date: formatUpdatedAt(report.createdAt ?? ''),
              })}
            </p>
          </li>
        ))}
      </ul>
      {hidden > 0 && (
        <p className={styles.text}>{t('moderation.olderReports', { count: hidden })}</p>
      )}
      <ReportDetails user={user} listing={listing} />

      {user?.suspended && <Alert tone="warning">{t('moderation.alreadySuspended')}</Alert>}
      {item.own && <Alert tone="warning">{t('moderation.own')}</Alert>}

      {!item.own && step === null && (
        <div className={styles.buttons}>
          {decisions.map((decision) => (
            <Button key={decision} variant="secondary" onClick={() => setStep(decision)}>
              {t(`moderation.action.${decision}`)}
            </Button>
          ))}
        </div>
      )}
      {step !== null && (
        <>
          {step === 'SUSPEND_USER' && (user?.openOrders ?? 0) > 0 && (
            <Alert tone="warning">
              {t('moderation.openOrdersWarning', { count: user?.openOrders })}
            </Alert>
          )}
          <ModerationForm
            action={step}
            saving={saving}
            onSubmit={(reason) =>
              onModerate({ about: 'REPORT', id: item.reportId ?? 0, action: step, reason })
            }
            onCancel={() => setStep(null)}
          />
        </>
      )}
    </Card>
  )
}
