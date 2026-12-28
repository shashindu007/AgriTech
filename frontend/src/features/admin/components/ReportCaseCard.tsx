import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import type { CaseListing, Moderation, ReportCase, ReportDecision } from '../api/moderationQueries'
import { listingName } from './listingName'
import { ModerationForm } from './ModerationForm'
import { ReportDetails } from './ReportDetails'
import styles from './Verification.module.css'

type ReportCaseCardProps = {
  item: ReportCase
  saving: boolean
  onModerate: (moderation: Moderation) => void
}

/** What the administrator is about to do. The listing is only there for a decision about one. */
type Step = { action: ReportDecision; listingId?: number }

/** What can be done with one of the listings */
function actionsFor({ canHide, canRemove, alreadyHandled }: CaseListing) {
  return [
    ...(alreadyHandled ? (['ALREADY_HANDLED'] as const) : []),
    ...(canHide ? (['HIDE_LISTING'] as const) : []),
    ...(canRemove ? (['REMOVE_LISTING'] as const) : []),
  ]
}

/**
 * All open reports about one listing or user, with the decisions that are possible. A seller can be
 * reported from several listings: each of them has its own buttons.
 */
export function ReportCaseCard({ item, saving, onModerate }: Readonly<ReportCaseCardProps>) {
  const { t, i18n } = useTranslation(['admin', 'marketplace'])
  const [chosen, setStep] = useState<Step | null>(null)
  const { user, listings = [], reports = [], reportCount = 0 } = item
  const aboutListing = item.targetType === 'LISTING'
  const first = listings[0]?.listing
  const name = aboutListing && first ? listingName(first, i18n.language) : user?.fullName
  const hidden = reportCount - reports.length
  const several = listings.length > 1

  // After a listing is hidden or removed, the case can stay with the reports about the others
  const gone =
    chosen?.listingId !== undefined &&
    !listings.some(
      (each) =>
        each.listing?.id === chosen.listingId &&
        actionsFor(each).some((action) => action === chosen.action),
    )
  const step = gone ? null : chosen

  const numberOf = (listingId?: number | null) =>
    listings.findIndex(({ listing }) => listing?.id === listingId) + 1

  const decisions: ReportDecision[] = [
    'DISMISS',
    'WARN',
    ...(item.canSuspend ? (['SUSPEND_USER'] as const) : []),
  ]
  const form = step && (
    <ModerationForm
      action={step.action}
      saving={saving}
      onSubmit={(reason) =>
        onModerate({ about: 'REPORT', id: item.reportId ?? 0, ...step, reason })
      }
      onCancel={() => setStep(null)}
    />
  )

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
            {several && numberOf(report.listingId) > 0 && (
              <p className={styles.text}>
                {t('moderation.fromListing', { number: numberOf(report.listingId) })}
              </p>
            )}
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

      {listings.map(({ listing, ...can }, index) => (
        <div
          key={listing?.id}
          className={several ? styles.part : styles.step}
          role="group"
          aria-label={t('moderation.fromListing', { number: index + 1 })}
        >
          {several && (
            <p className={styles.question}>{t('moderation.fromListing', { number: index + 1 })}</p>
          )}
          <ReportDetails listing={listing} />
          {step === null && actionsFor(can).length > 0 && (
            <div className={styles.buttons}>
              {actionsFor(can).map((action) => (
                <Button
                  key={action}
                  variant="secondary"
                  onClick={() => setStep({ action, listingId: listing?.id })}
                >
                  {t(`moderation.action.${action}`)}
                </Button>
              ))}
            </div>
          )}
          {step?.listingId !== undefined && step.listingId === listing?.id && (
            <>
              {several && <p className={styles.text}>{t('moderation.othersStay')}</p>}
              {form}
            </>
          )}
        </div>
      ))}
      <ReportDetails user={user} />

      {user?.suspended && <Alert tone="warning">{t('moderation.alreadySuspended')}</Alert>}
      {item.own && <Alert tone="warning">{t('moderation.own')}</Alert>}

      {!item.own && step === null && (
        <div className={styles.buttons}>
          {decisions.map((action) => (
            <Button key={action} variant="secondary" onClick={() => setStep({ action })}>
              {t(`moderation.action.${action}`)}
            </Button>
          ))}
        </div>
      )}
      {step !== null && step.listingId === undefined && (
        <>
          {step.action === 'SUSPEND_USER' && (user?.openOrders ?? 0) > 0 && (
            <Alert tone="warning">
              {t('moderation.openOrdersWarning', { count: user?.openOrders })}
            </Alert>
          )}
          {form}
        </>
      )}
    </Card>
  )
}
