import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { CropSelect, UnitSelect } from '../../../components/form'
import { MasterDataSelect } from '../../../components/form/MasterDataSelect'
import { Button, Input, Select, Textarea } from '../../../components/ui'
import { useVarieties } from '../api/queries'
import type { CropErrorKey } from '../schemas/amounts'
import {
  SEASONS,
  cropCycleSchema,
  emptyCropCycle,
  type CropCycleValues,
} from '../schemas/cropCycleSchemas'
import styles from './CropRecordForms.module.css'

/** A plot the farmer can plant on. Filled from the farms module once its API is ready. */
export type PlotChoice = { id: number; name: string }

type CropCycleFormProps = {
  /** The farmer's own plots; empty until the farms API is connected */
  plots: readonly PlotChoice[]
  onSave: (values: CropCycleValues) => void | Promise<void>
  pending?: boolean
}

/**
 * Plan a crop on a plot (ATC-016): crop, optional variety and season, planting and expected
 * harvest dates, and an optional planned quantity with its unit. The planned quantity is a
 * plan, not a harvest (ATC-021). The same rules as the server (CropCycleRules).
 */
export function CropCycleForm({ plots, onSave, pending = false }: Readonly<CropCycleFormProps>) {
  const { t } = useTranslation('crops')
  const {
    control,
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<CropCycleValues>({
    resolver: zodResolver(cropCycleSchema),
    defaultValues: emptyCropCycle,
  })

  const cropId = useWatch({ control, name: 'cropId' })
  const varieties = useVarieties(cropId ? Number(cropId) : undefined)

  const field = (name: keyof CropCycleValues) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as CropErrorKey}`) : undefined,
      ...register(name),
    }
  }

  const cropField = field('cropId')

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Select
          label={t('cycle.plot')}
          hint={plots.length === 0 ? t('cycle.plotHint') : undefined}
          disabled={plots.length === 0}
          {...field('plotId')}
        >
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {plots.map((plot) => (
            <option key={plot.id} value={String(plot.id)}>
              {plot.name}
            </option>
          ))}
        </Select>
        <CropSelect
          label={t('cycle.crop')}
          {...cropField}
          onChange={(event) => {
            // A variety belongs to one crop, so a new crop clears it
            setValue('varietyId', '')
            void cropField.onChange(event)
          }}
        />
        <MasterDataSelect
          label={t('cycle.variety')}
          rows={varieties.data}
          isPending={cropId !== '' && varieties.isPending}
          isError={varieties.isError}
          disabled={cropId === ''}
          {...field('varietyId')}
        />
        <Select label={t('cycle.season')} {...field('season')}>
          <option value="">{t('cycle.noSeason')}</option>
          {SEASONS.map((season) => (
            <option key={season} value={season}>
              {t(`season.${season}`)}
            </option>
          ))}
        </Select>
        <Input type="date" label={t('cycle.plantingDate')} {...field('plantingDate')} />
        <Input
          type="date"
          label={t('cycle.expectedHarvestDate')}
          {...field('expectedHarvestDate')}
        />
        <Input
          inputMode="decimal"
          label={t('cycle.plannedQuantity')}
          hint={t('cycle.plannedQuantityHint')}
          {...field('plannedQuantity')}
        />
        <UnitSelect kind="WEIGHT" label={t('cycle.plannedUnit')} {...field('plannedUnitId')} />
      </div>
      <Textarea label={t('cycle.notes')} rows={3} {...field('notes')} />
      <Button type="submit" withIcon disabled={pending}>
        {t('cycle.save')}
      </Button>
    </form>
  )
}
