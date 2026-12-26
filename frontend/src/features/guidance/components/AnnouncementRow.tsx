import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { District } from '../../../components/form'
import { Badge, Button, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import {
  useCorrectAnnouncement,
  useEndAnnouncement,
  type AdminAnnouncement,
} from '../api/announcements'
import { useAudience } from '../hooks/useAudience'
import { toCorrectedAnnouncement } from '../schemas/announcementSchemas'
import { ActionError } from './ActionError'
import { AnnouncementForm } from './AnnouncementForm'
import styles from './Announcements.module.css'
import { ReasonForm } from './ReasonForm'

const TONES = { PLANNED: 'alert', SHOWN: 'green', OVER: 'neutral' } as const

type AnnouncementRowProps = {
  announcement: AdminAnnouncement & { id: number }
  districts: readonly District[]
}

/** One announcement in the admin list. Until it is over it can be corrected or ended (ATC-095). */
export function AnnouncementRow({ announcement, districts }: Readonly<AnnouncementRowProps>) {
  const { t, i18n } = useTranslation('announcements')
  const audience = useAudience()
  const [form, setForm] = useState<'correct' | 'end'>()
  // The version that was opened. The list may load again while the form is open, and a newer version
  // must not hide that somebody else changed the announcement.
  const [version, setVersion] = useState(0)
  const correct = useCorrectAnnouncement(announcement.id)
  const end = useEndAnnouncement(announcement.id)
  const state = announcement.state ?? 'OVER'
  const open = state === 'OVER' ? undefined : form

  const show = (next: 'correct' | 'end' | undefined) => {
    correct.reset()
    end.reset()
    setVersion(announcement.version ?? 0)
    setForm(next)
  }

  return (
    <Tile className={styles.row}>
      <p className={styles.title}>
        {i18n.language === 'si' ? announcement.titleSi : announcement.titleEn}
        <Badge tone={TONES[state]}>{t(`state.${state}`)}</Badge>
      </p>
      <p>{audience(announcement.role, announcement.districtIds)}</p>
      <p className={styles.quiet}>
        {t('days', {
          from: formatReportDate(announcement.startsOn ?? ''),
          to: formatReportDate(announcement.endsOn ?? ''),
        })}
        {announcement.endedAt && ` · ${t('admin.endedEarly')}`}
      </p>
      <details className={styles.texts}>
        <summary>{t('admin.showText')}</summary>
        <p className={styles.text} lang="si">
          {announcement.textSi}
        </p>
        <p className={styles.text} lang="en">
          {announcement.textEn}
        </p>
      </details>
      {state !== 'OVER' && (
        <div className={styles.buttons}>
          {open ? (
            <Button variant="secondary" onClick={() => show(undefined)}>
              {t('admin.cancel')}
            </Button>
          ) : (
            <>
              <Button variant="secondary" onClick={() => show('correct')}>
                {t('admin.correct')}
              </Button>
              <Button variant="secondary" onClick={() => show('end')}>
                {t('admin.end')}
              </Button>
            </>
          )}
        </div>
      )}
      <ActionError error={correct.error ?? end.error} />
      {open === 'correct' && (
        <AnnouncementForm
          announcement={announcement}
          districts={districts}
          submitLabel={t('admin.save')}
          pending={correct.isPending}
          onSave={async (values) => {
            await correct.mutateAsync(toCorrectedAnnouncement(values, version))
            setForm(undefined)
          }}
        />
      )}
      {open === 'end' && (
        <ReasonForm
          label={t('admin.endLabel')}
          hint={t('admin.endHint')}
          submitLabel={t('admin.end')}
          pending={end.isPending}
          onSubmit={async (reason) => {
            await end.mutateAsync(reason)
            setForm(undefined)
          }}
        />
      )}
    </Tile>
  )
}
