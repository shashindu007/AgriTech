import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { UnitSelect, useActiveUnits } from '../../../components/form'
import { Button, Input, Select, Textarea } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import { useQualityGrades } from '../api/queries'
import type { CropErrorKey } from '../schemas/amounts'
import { emptyHarvest, harvestSchema, type HarvestValues } from '../schemas/harvestSchemas'
import styles from './CropRecordForms.module.css'

type HarvestFormProps = {
  /** The crop, to offer its quality grades */
  cropId: number
  /** A harvest cannot be earlier ("2026-09-01") */
  plantingDate: string
  onSave: (values: HarvestValues) => void
  onClose: () => void
  pending: boolean
}

/** What was really harvested on a day, with an optional grade, loss and notes (ATC-022). */
export function HarvestForm({
  cropId,
  plantingDate,
  onSave,
  onClose,
  pending,
}: Readonly<HarvestFormProps>) {
  const { t } = useTranslation('crops')
  const today = todayInSriLanka()
  const units = useActiveUnits()
  const countUnits = units.data
    ?.filter((unit) => unit.kind === 'COUNT')
    .map((unit) => String(unit.id))
  const grades = useQualityGrades(cropId)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<HarvestValues>({
    resolver: zodResolver(harvestSchema({ plantingDate, today, countUnits })),
    defaultValues: { ...emptyHarvest, harvestDate: today },
  })

  const field = (name: keyof HarvestValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as CropErrorKey}`) : undefined,
      ...register(name),
    }
  }

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Input
          type="date"
          min={plantingDate}
          max={today}
          label={t('harvest.date')}
          {...field('harvestDate')}
        />
        <Input inputMode="decimal" label={t('harvest.quantity')} {...field('quantity')} />
        <UnitSelect kind={['WEIGHT', 'COUNT']} label={t('harvest.unit')} {...field('unitId')} />
        <Select
          label={t('harvest.grade')}
          disabled={grades.isPending}
          {...field('gradeId')}
          error={grades.isError ? t('select.loadError', { ns: 'common' }) : undefined}
        >
          <option value="">{t('harvest.noGrade')}</option>
          {grades.data?.map((grade) => (
            <option key={grade.id} value={String(grade.id)}>
              {[grade.code, grade.description].filter(Boolean).join(' · ')}
            </option>
          ))}
        </Select>
        <Input
          inputMode="decimal"
          label={t('harvest.lossQuantity')}
          hint={t('harvest.lossHint')}
          {...field('lossQuantity')}
        />
        <Input label={t('harvest.lossReason')} {...field('lossReason')} />
      </div>
      <Textarea label={t('harvest.notes')} rows={3} {...field('notes')} />
      <div className={styles.buttons}>
        <Button type="submit" disabled={pending}>
          {pending ? t('cycle.saving') : t('harvest.save')}
        </Button>
        <Button variant="secondary" onClick={onClose} disabled={pending}>
          {t('stage.close')}
        </Button>
      </div>
    </form>
  )
}
