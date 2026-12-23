import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import type { District } from '../../../components/form/masterDataQueries'
import { Badge, Button, Textarea, Tile } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useCorrectWarning, useEndWarning } from '../api/mutations'
import type { AdminWeatherWarning } from '../api/queries'
import {
  endSchema,
  toCorrectedWarning,
  type EndValues,
  type WarningErrorKey,
} from '../schemas/warningSchemas'
import { WarningDetails } from './WarningDetails'
import { WarningForm } from './WarningForm'
import { WarningSaveError } from './WarningSaveError'
import styles from './Warnings.module.css'

type WarningRowProps = {
  warning: AdminWeatherWarning & { id: number }
  districts: District[]
}

/** One warning in the admin list. An active one can be corrected or ended (ATC-035). */
export function WarningRow({ warning, districts }: Readonly<WarningRowProps>) {
  const { t, i18n } = useTranslation('weather')
  const [open, setOpen] = useState<'correct' | 'end'>()
  // The version that was opened. The list may load again while the form is open, and a newer version
  // must not hide that somebody else changed the warning.
  const [version, setVersion] = useState(0)
  const correct = useCorrectWarning(warning.id)
  const end = useEndWarning(warning.id)

  const names = (warning.districtIds ?? []).map((id) => {
    const district = districts.find((item) => item.id === id)
    return district ? nameIn(district, i18n.language) : t('admin.deactivated', { id })
  })
  const show = (next: 'correct' | 'end' | undefined) => {
    correct.reset()
    end.reset()
    setVersion(warning.version ?? 0)
    setOpen(next)
  }

  return (
    <Tile className={styles.row}>
      <p className={styles.rowTitle}>
        {i18n.language === 'si' ? warning.titleSi : warning.titleEn}
      </p>
      <div className={styles.badges}>
        {warning.severity && (
          <Badge tone="alert">{t(`warnings.severity.${warning.severity}`)}</Badge>
        )}
        <Badge tone={warning.active ? 'green' : 'neutral'}>
          {t(warning.active ? 'admin.active' : 'admin.over')}
        </Badge>
      </div>
      <WarningDetails warning={warning} />
      <p className={styles.line}>
        {t('admin.districts')} {names.join(', ')}
      </p>
      <details className={styles.messages}>
        <summary>{t('admin.showMessage')}</summary>
        <p className={styles.message} lang="si">
          {warning.messageSi}
        </p>
        <p className={styles.message} lang="en">
          {warning.messageEn}
        </p>
      </details>
      {warning.active && (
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
      <WarningSaveError error={correct.error ?? end.error} />
      {warning.active && open === 'correct' && (
        <WarningForm
          warning={warning}
          districts={districts}
          submitLabel={t('admin.save')}
          pending={correct.isPending}
          onSave={async (values) => {
            await correct.mutateAsync(toCorrectedWarning(values, version))
            setOpen(undefined)
          }}
        />
      )}
      {warning.active && open === 'end' && (
        <EndForm
          pending={end.isPending}
          onEnd={(reason) => end.mutate(reason, { onSuccess: () => setOpen(undefined) })}
        />
      )}
    </Tile>
  )
}

type EndFormProps = {
  pending: boolean
  onEnd: (reason: string) => void
}

function EndForm({ pending, onEnd }: Readonly<EndFormProps>) {
  const { t } = useTranslation('weather')
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<EndValues>({ resolver: zodResolver(endSchema), defaultValues: { reason: '' } })
  const error = errors.reason?.message
  const submit = handleSubmit(({ reason }) => onEnd(reason))

  return (
    <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
      <Textarea
        rows={2}
        label={t('admin.endLabel')}
        hint={t('admin.endHint')}
        error={error ? t(`admin.errors.${error as WarningErrorKey}`) : undefined}
        {...register('reason')}
      />
      <Button type="submit" disabled={pending}>
        {t('admin.end')}
      </Button>
    </form>
  )
}
