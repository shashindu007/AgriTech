import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Badge, Button, Card } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import type { HandledAction, Moderation, SuspendedUser } from '../api/moderationQueries'
import { listingName } from './listingName'
import { ModerationForm } from './ModerationForm'
import { ReportDetails } from './ReportDetails'
import styles from './Verification.module.css'

type OnModerate = (moderation: Moderation) => void

/** A decision that was made. A listing that is still hidden can be shown again from here. */
export function HandledActionCard({
  item,
  saving,
  onModerate,
}: Readonly<{ item: HandledAction; saving: boolean; onModerate: OnModerate }>) {
  const { t, i18n } = useTranslation('admin')
  const { listing } = item
  const names = [listing && listingName(listing, i18n.language), item.userName]

  return (
    <Card
      title={names.filter(Boolean).join(' · ')}
      action={<Badge>{t(`moderation.done.${item.action ?? 'DISMISS'}`)}</Badge>}
    >
      <p className={styles.text}>
        {t('moderation.handledBy', {
          name: item.adminName,
          date: formatUpdatedAt(item.createdAt ?? ''),
        })}
        {(item.reportCount ?? 0) > 0 &&
          ` · ${t('moderation.reports', { count: item.reportCount })}`}
      </p>
      <p className={styles.text}>{t('moderation.reasonWas', { reason: item.reason })}</p>
      {item.action === 'HIDE' && item.canShowAgain && (
        <TakeBack
          action="SHOW_AGAIN"
          saving={saving}
          onSubmit={(reason) =>
            onModerate({ about: 'LISTING', id: listing?.id ?? 0, action: 'SHOW_AGAIN', reason })
          }
        />
      )}
    </Card>
  )
}

export function SuspendedUserCard({
  item,
  saving,
  onModerate,
}: Readonly<{ item: SuspendedUser; saving: boolean; onModerate: OnModerate }>) {
  const { t } = useTranslation('admin')

  return (
    <Card title={item.user?.fullName ?? ''}>
      {item.suspendedAt && (
        <p className={styles.text}>
          {t('moderation.suspendedSince', { date: formatUpdatedAt(item.suspendedAt) })}
        </p>
      )}
      {item.reason && (
        <p className={styles.text}>{t('moderation.reasonWas', { reason: item.reason })}</p>
      )}
      <ReportDetails user={item.user} />
      <TakeBack
        action="LIFT_SUSPENSION"
        saving={saving}
        onSubmit={(reason) =>
          onModerate({ about: 'USER', id: item.user?.id ?? 0, action: 'LIFT_SUSPENSION', reason })
        }
      />
    </Card>
  )
}

type TakeBackProps = {
  action: 'SHOW_AGAIN' | 'LIFT_SUSPENSION'
  saving: boolean
  onSubmit: (reason: string) => void
}

function TakeBack({ action, saving, onSubmit }: Readonly<TakeBackProps>) {
  const { t } = useTranslation('admin')
  const [open, setOpen] = useState(false)

  if (!open) {
    return (
      <div className={styles.buttons}>
        <Button variant="secondary" onClick={() => setOpen(true)}>
          {t(`moderation.action.${action}`)}
        </Button>
      </div>
    )
  }
  return (
    <ModerationForm
      action={action}
      saving={saving}
      onSubmit={onSubmit}
      onCancel={() => setOpen(false)}
    />
  )
}
