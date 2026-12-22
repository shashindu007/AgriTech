import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { CropSelect, UnitSelect } from '../../../components/form'
import { MasterDataSelect } from '../../../components/form/MasterDataSelect'
import { Alert, Button, Input, Select, Textarea } from '../../../components/ui'
import { useVarieties, type CropCycle } from '../api/queries'
import type { CropErrorKey } from '../schemas/amounts'
import {
  SEASONS,
  cropCycleSchema,
  emptyCropCycle,
  valuesOf,
  type CropCycleValues,
} from '../schemas/cropCycleSchemas'
import styles from './CropRecordForms.module.css'

/** A plot the farmer can plant on. */
export type PlotChoice = { id: number; name: string }

type CropCycleFormProps = {
  /** The farmer's own plots */
  plots: readonly PlotChoice[]
  /** The saved cycle to change; leave out to plan a new crop */
  cycle?: CropCycle
  onSave: (values: CropCycleValues) => void | Promise<void>
  onCancel?: () => void
  pending?: boolean
  /** Why the last save failed, shown above the buttons */
  problem?: string
}

/**
 * Plan a crop on a plot (ATC-016): crop, optional variety and season, planting and expected
 * harvest dates, and an optional planned quantity with its unit. The farmer sees it as the
 * expected harvest, not an actual one (ATC-021). The same rules as the server (CropCycleRules).
 *
 * A saved cycle keeps its plot and crop, so only the other fields are shown for it.
 */
export function CropCycleForm({
  plots,
  cycle,
  onSave,
  onCancel,
  pending = false,
  problem,
}: Readonly<CropCycleFormProps>) {
  const { t } = useTranslation('crops')
  const {
    control,
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<CropCycleValues>({
    resolver: zodResolver(cropCycleSchema),
    defaultValues: cycle ? valuesOf(cycle) : emptyCropCycle,
  })

  const cropId = useWatch({ control, name: 'cropId' })
  const varieties = useVarieties(cropId ? Number(cropId) : undefined)
  // A deactivated variety is not offered for a new choice, but a saved cycle keeps its own
  const varietyRows =
    cycle?.varietyId && varieties.data?.every((variety) => variety.id !== cycle.varietyId)
      ? [...varieties.data, { id: cycle.varietyId, ...cycle.variety }]
      : varieties.data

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
        {!cycle && (
          <>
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
          </>
        )}
        <MasterDataSelect
          label={t('cycle.variety')}
          rows={varietyRows}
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
        <UnitSelect
          kind="WEIGHT"
          saved={
            cycle?.plannedUnitId ? { id: cycle.plannedUnitId, ...cycle.plannedUnit } : undefined
          }
          label={t('cycle.plannedUnit')}
          {...field('plannedUnitId')}
        />
      </div>
      <Textarea label={t('cycle.notes')} rows={3} {...field('notes')} />
      {problem && <Alert tone="error">{problem}</Alert>}
      <div className={styles.buttons}>
        <Button type="submit" withIcon disabled={pending}>
          {pending ? t('cycle.saving') : t('cycle.save')}
        </Button>
        {onCancel && (
          <Button variant="secondary" onClick={onCancel} disabled={pending}>
            {t('cycle.cancel')}
          </Button>
        )}
      </div>
    </form>
  )
}
