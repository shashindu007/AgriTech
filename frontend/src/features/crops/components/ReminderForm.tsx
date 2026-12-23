import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Input, Select } from '../../../components/ui'
import type { Reminder } from '../api/reminderQueries'
import {
  REMINDER_TYPES,
  REPEATS,
  newReminder,
  reminderSchema,
  valuesOf,
  type ReminderErrorKey,
  type ReminderStart,
  type ReminderValues,
} from '../schemas/reminderSchemas'
import styles from './CropRecordForms.module.css'

/** A crop or plot to choose: "crop:21" or "plot:9" with the name on the screen. */
export type PlaceChoice = { value: string; name: string }

type ReminderFormProps = {
  crops: readonly PlaceChoice[]
  plots: readonly PlaceChoice[]
  /** The saved reminder to change; leave out for a new one */
  reminder?: Reminder
  /** What a new one starts with */
  start?: ReminderStart
  onSave: (values: ReminderValues) => void
  onCancel: () => void
  pending: boolean
  /** Why the last save failed, shown above the buttons */
  problem?: string
}

/** A task reminder (ATC-036): the work, its crop or plot, the time and how it repeats. */
export function ReminderForm({
  crops,
  plots,
  reminder,
  start,
  onSave,
  onCancel,
  pending,
  problem,
}: Readonly<ReminderFormProps>) {
  const { t } = useTranslation('reminders')
  const saved = reminder && valuesOf(reminder)
  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<ReminderValues>({
    resolver: zodResolver(reminderSchema(saved?.dueAt)),
    defaultValues: saved ?? newReminder(new Date(), start),
  })
  const [type, repeat] = useWatch({ control, name: ['reminderType', 'repeat'] })
  const other = type === 'OTHER'

  const field = (name: keyof ReminderValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as ReminderErrorKey}`) : undefined,
      ...register(name),
    }
  }
  const options = (places: readonly PlaceChoice[]) =>
    places.map(({ value, name }) => (
      <option key={value} value={value}>
        {name}
      </option>
    ))

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Select label={t('form.type')} {...field('reminderType')}>
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {REMINDER_TYPES.map((choice) => (
            <option key={choice} value={choice}>
              {t(`type.${choice}`)}
            </option>
          ))}
        </Select>
        <Select
          label={other ? t('form.placeOptional') : t('form.place')}
          hint={crops.length + plots.length === 0 ? t('form.noPlaces') : undefined}
          {...field('place')}
        >
          <option value="">
            {other ? t('form.noPlace') : t('select.choose', { ns: 'common' })}
          </option>
          {crops.length > 0 && <optgroup label={t('form.crops')}>{options(crops)}</optgroup>}
          {plots.length > 0 && <optgroup label={t('form.plots')}>{options(plots)}</optgroup>}
        </Select>
        <Input
          label={other ? t('form.title') : t('form.titleOptional')}
          hint={other ? t('form.titleHint') : undefined}
          maxLength={120}
          {...field('title')}
        />
        <Input
          type="datetime-local"
          label={t('form.dueAt')}
          hint={t('form.dueAtHint')}
          {...field('dueAt')}
        />
        <Select label={t('form.repeat')} {...field('repeat')}>
          {REPEATS.map((choice) => (
            <option key={choice} value={choice}>
              {t(`repeat.${choice}`)}
            </option>
          ))}
        </Select>
        {repeat === 'days' && (
          <Input inputMode="numeric" label={t('form.days')} {...field('days')} />
        )}
        {repeat !== 'no' && (
          <Input
            type="date"
            label={t('form.repeatUntil')}
            hint={t('form.repeatUntilHint')}
            {...field('repeatUntil')}
          />
        )}
      </div>
      {problem && <Alert tone="error">{problem}</Alert>}
      <div className={styles.buttons}>
        <Button type="submit" withIcon disabled={pending}>
          {pending ? t('form.saving') : t('form.save')}
        </Button>
        <Button variant="secondary" onClick={onCancel} disabled={pending}>
          {t('form.cancel')}
        </Button>
      </div>
    </form>
  )
}
