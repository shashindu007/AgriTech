import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { UnitSelect } from '../../../components/form'
import { Button, Input, Select, Textarea } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import {
  ACTIVITY_TYPES,
  activitySchema,
  type ActivityInput,
  type ActivityValues,
} from '../schemas/activitySchemas'
import type { CropErrorKey } from '../schemas/amounts'
import styles from './CropRecordForms.module.css'

/** Fertilizer use needs its product and amount, so it has its own form (FertilizerForm). */
const OFFERED = ACTIVITY_TYPES.filter((type) => type !== 'FERTILIZING')

type ActivityFormProps = {
  onSave: (values: ActivityValues) => void
  onClose: () => void
  pending: boolean
}

/** Work done for a crop on a day (ATC-018). Only watering asks for an amount, and it is optional. */
export function ActivityForm({ onSave, onClose, pending }: Readonly<ActivityFormProps>) {
  const { t } = useTranslation('crops')
  const today = todayInSriLanka()
  const {
    control,
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<ActivityInput, unknown, ActivityValues>({
    resolver: zodResolver(activitySchema),
    defaultValues: {
      activityType: '',
      activityDate: today,
      waterAmount: '',
      waterUnitId: '',
      notes: '',
    },
  })
  const watering = useWatch({ control, name: 'activityType' }) === 'WATERING'

  const field = (name: keyof ActivityInput) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as CropErrorKey}`) : undefined,
      ...register(name),
    }
  }
  const typeField = field('activityType')

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Select
          label={t('activity.type')}
          {...typeField}
          onChange={(event) => {
            // The water fields are hidden for other work, so nothing may stay in them
            setValue('waterAmount', '')
            setValue('waterUnitId', '')
            void typeField.onChange(event)
          }}
        >
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {OFFERED.map((type) => (
            <option key={type} value={type}>
              {t(`activity.${type}`)}
            </option>
          ))}
        </Select>
        <Input type="date" max={today} label={t('activity.date')} {...field('activityDate')} />
        {watering && (
          <>
            <Input
              inputMode="decimal"
              label={t('activity.waterAmount')}
              {...field('waterAmount')}
            />
            <UnitSelect kind="VOLUME" label={t('activity.waterUnit')} {...field('waterUnitId')} />
          </>
        )}
      </div>
      <Textarea
        label={t('activity.notes')}
        hint={watering ? t('activity.waterMethodHint') : undefined}
        rows={3}
        {...field('notes')}
      />
      <div className={styles.buttons}>
        <Button type="submit" disabled={pending}>
          {pending ? t('cycle.saving') : t('activity.save')}
        </Button>
        <Button variant="secondary" onClick={onClose} disabled={pending}>
          {t('stage.close')}
        </Button>
      </div>
    </form>
  )
}
