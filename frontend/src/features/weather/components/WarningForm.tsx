import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import type { District } from '../../../components/form/masterDataQueries'
import { Button, Input, Select, Textarea } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import type { AdminWeatherWarning } from '../api/queries'
import {
  SEVERITIES,
  warningSchema,
  type WarningErrorKey,
  type WarningValues,
} from '../schemas/warningSchemas'
import { toFieldValue } from '../../../lib/sriLankaTime'
import styles from './Warnings.module.css'

const FIELDS = [
  'severity',
  'titleEn',
  'titleSi',
  'messageEn',
  'messageSi',
  'sourceUrl',
  'issuedAt',
  'validUntil',
  'districtIds',
  'reason',
] as const satisfies readonly (keyof WarningValues)[]

type WarningFormProps = {
  /** The warning to correct, or undefined for a new one. A correction needs a reason. */
  warning?: AdminWeatherWarning
  /** Active districts */
  districts: District[]
  submitLabel: string
  pending: boolean
  /** Sends the warning; the form is cleared when a new one was saved */
  onSave: (values: WarningValues) => Promise<unknown>
}

const startValues = (warning?: AdminWeatherWarning): WarningValues => ({
  severity: warning?.severity ?? '',
  titleEn: warning?.titleEn ?? '',
  titleSi: warning?.titleSi ?? '',
  messageEn: warning?.messageEn ?? '',
  messageSi: warning?.messageSi ?? '',
  sourceUrl: warning?.sourceUrl ?? '',
  issuedAt: toFieldValue(warning?.issuedAt),
  validUntil: toFieldValue(warning?.validUntil),
  districtIds: (warning?.districtIds ?? []).map(String),
  reason: '',
})

/** Adds an official warning, or corrects one with a reason (ATC-035). */
export function WarningForm({
  warning,
  districts,
  submitLabel,
  pending,
  onSave,
}: Readonly<WarningFormProps>) {
  const { t, i18n } = useTranslation('weather')
  const correcting = warning !== undefined
  const schema = useMemo(() => warningSchema(correcting), [correcting])
  const {
    register,
    handleSubmit,
    reset,
    setError,
    setValue,
    formState: { errors },
  } = useForm<WarningValues>({
    resolver: zodResolver(schema),
    defaultValues: startValues(warning),
  })

  const submit = handleSubmit(async (values) => {
    try {
      await onSave(values)
      if (!correcting) {
        reset()
      }
    } catch (error) {
      for (const name of invalidFields(error)) {
        setError(name, { message: 'serverInvalid' })
      }
      // The page shows why it failed (WarningSaveError)
    }
  })

  const errorOf = (name: (typeof FIELDS)[number]) => {
    const key = errors[name]?.message
    return key ? t(`admin.errors.${key as WarningErrorKey}`) : undefined
  }
  const field = (name: (typeof FIELDS)[number]) => ({ error: errorOf(name), ...register(name) })

  // A warning keeps a district that was deactivated later, so it needs its checkbox too
  const deactivated = (warning?.districtIds ?? []).filter(
    (id) => !districts.some((district) => district.id === id),
  )
  const choices = [
    ...districts.map((district) => ({
      id: String(district.id),
      name: nameIn(district, i18n.language),
    })),
    ...deactivated.map((id) => ({ id: String(id), name: t('admin.deactivated', { id }) })),
  ]

  return (
    <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
      <div className={styles.fields}>
        <Select label={t('admin.field.severity')} {...field('severity')}>
          <option value="">{t('admin.field.choose')}</option>
          {SEVERITIES.map((severity) => (
            <option key={severity} value={severity}>
              {t(`warnings.severity.${severity}`)}
            </option>
          ))}
        </Select>
        <Input type="url" label={t('admin.field.sourceUrl')} {...field('sourceUrl')} />
        <Input
          type="datetime-local"
          label={t('admin.field.issuedAt')}
          hint={t('admin.field.timeHint')}
          {...field('issuedAt')}
        />
        <Input
          type="datetime-local"
          label={t('admin.field.validUntil')}
          hint={t('admin.field.timeHint')}
          {...field('validUntil')}
        />
        <Input lang="si" label={t('admin.field.titleSi')} {...field('titleSi')} />
        <Input lang="en" label={t('admin.field.titleEn')} {...field('titleEn')} />
        <Textarea lang="si" rows={5} label={t('admin.field.messageSi')} {...field('messageSi')} />
        <Textarea lang="en" rows={5} label={t('admin.field.messageEn')} {...field('messageEn')} />
      </div>
      <fieldset className={styles.fieldset}>
        <legend className={styles.legend}>{t('admin.field.districts')}</legend>
        <Button
          variant="secondary"
          onClick={() =>
            setValue(
              'districtIds',
              choices.map(({ id }) => id),
              { shouldValidate: true },
            )
          }
        >
          {t('admin.field.allDistricts')}
        </Button>
        <div className={styles.checks}>
          {choices.map(({ id, name }) => (
            <label key={id} className={styles.check}>
              <input type="checkbox" value={id} {...register('districtIds')} />
              {name}
            </label>
          ))}
        </div>
        {errors.districtIds && (
          <p role="alert" className={styles.error}>
            {errorOf('districtIds')}
          </p>
        )}
      </fieldset>
      {correcting && <Textarea rows={2} label={t('admin.field.reason')} {...field('reason')} />}
      <Button type="submit" disabled={pending}>
        {submitLabel}
      </Button>
    </form>
  )
}

/** The form fields the server did not accept (400), or none for any other failure. */
function invalidFields(error: unknown) {
  if (!(error instanceof ApiError) || error.code !== 'VALIDATION_FAILED') {
    return []
  }
  const body = error.body as { errors?: { field?: string }[] } | null
  const refused = (body?.errors ?? []).map(({ field }) => field)
  return FIELDS.filter((name) => refused.includes(name))
}
