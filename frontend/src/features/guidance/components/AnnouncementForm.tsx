import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { DistrictChecks, type District } from '../../../components/form'
import { Button, Input, Select, Textarea } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import { markRefusedFields } from '../../../lib/refusedFields'
import type { AdminAnnouncement } from '../api/announcements'
import { useAudience } from '../hooks/useAudience'
import {
  announcementSchema,
  AUDIENCE_ROLES,
  type AnnouncementErrorKey,
  type AnnouncementValues,
} from '../schemas/announcementSchemas'
import styles from './Announcements.module.css'
import { invalidFields } from './serverErrors'

const FIELDS = [
  'titleEn',
  'titleSi',
  'textEn',
  'textSi',
  'role',
  'districtIds',
  'startsOn',
  'endsOn',
  'reason',
] as const satisfies readonly (keyof AnnouncementValues)[]

type AnnouncementFormProps = {
  /** The announcement to correct, or undefined for a new one. A correction needs a reason. */
  announcement?: AdminAnnouncement
  /** Active districts */
  districts: readonly District[]
  submitLabel: string
  pending: boolean
  /** Sends the announcement; the form is cleared when a new one was saved */
  onSave: (values: AnnouncementValues) => Promise<unknown>
}

const startValues = (saved?: AdminAnnouncement): AnnouncementValues => ({
  titleEn: saved?.titleEn ?? '',
  titleSi: saved?.titleSi ?? '',
  textEn: saved?.textEn ?? '',
  textSi: saved?.textSi ?? '',
  role: saved?.role ?? '',
  districtIds: (saved?.districtIds ?? []).map(String),
  startsOn: saved?.startsOn ?? '',
  endsOn: saved?.endsOn ?? '',
  reason: '',
})

/** Publishes an announcement, or corrects one with a reason (ATC-095). */
export function AnnouncementForm({
  announcement,
  districts,
  submitLabel,
  pending,
  onSave,
}: Readonly<AnnouncementFormProps>) {
  const { t } = useTranslation('announcements')
  const audience = useAudience()
  const correcting = announcement !== undefined
  const today = todayInSriLanka()
  const {
    control,
    register,
    handleSubmit,
    reset,
    setError,
    getFieldState,
    setValue,
    formState: { errors },
  } = useForm<AnnouncementValues>({
    resolver: zodResolver(announcementSchema(today, announcement?.startsOn)),
    defaultValues: startValues(announcement),
  })
  const [role, districtIds] = useWatch({ control, name: ['role', 'districtIds'] })

  const submit = handleSubmit(async (values) => {
    try {
      await onSave(values)
      if (!correcting) reset()
    } catch (error) {
      const refused = invalidFields(error)
      markRefusedFields(
        { setError, getFieldState },
        FIELDS.filter((field) => refused.includes(field)),
        'serverInvalid',
      )
      // The page shows why it failed (ActionError)
    }
  })

  const errorOf = (name: (typeof FIELDS)[number]) => {
    const key = errors[name]?.message
    return key ? t(`errors.${key as AnnouncementErrorKey}`) : undefined
  }
  const field = (name: (typeof FIELDS)[number]) => ({ error: errorOf(name), ...register(name) })

  return (
    <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
      <div className={styles.fields}>
        <Input lang="si" label={t('field.titleSi')} {...field('titleSi')} />
        <Input lang="en" label={t('field.titleEn')} {...field('titleEn')} />
        <Textarea lang="si" rows={5} label={t('field.textSi')} {...field('textSi')} />
        <Textarea lang="en" rows={5} label={t('field.textEn')} {...field('textEn')} />
        <Input type="date" label={t('field.startsOn')} {...field('startsOn')} />
        <Input
          type="date"
          min={today}
          label={t('field.endsOn')}
          hint={t('field.endsOnHint')}
          {...field('endsOn')}
        />
        <Select label={t('field.role')} {...field('role')}>
          <option value="">{t('audience.ALL')}</option>
          {AUDIENCE_ROLES.map((choice) => (
            <option key={choice} value={choice}>
              {t(`audience.${choice}`)}
            </option>
          ))}
        </Select>
      </div>
      <DistrictChecks
        legend={t('field.districts')}
        hint={t('field.districtsHint')}
        districts={districts}
        saved={announcement?.districtIds}
        deactivatedName={(id) => t('audience.district', { id })}
        button={{
          label: t('field.everyDistrict'),
          onClick: () => setValue('districtIds', [], { shouldValidate: true }),
        }}
        field={register('districtIds')}
        error={errorOf('districtIds')}
      />
      <p role="status" className={styles.audience}>
        {t('field.preview', { audience: audience(role || null, districtIds.map(Number)) })}
      </p>
      {correcting && <Textarea rows={2} label={t('field.reason')} {...field('reason')} />}
      <Button type="submit" disabled={pending}>
        {submitLabel}
      </Button>
    </form>
  )
}
