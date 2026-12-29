import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card, Input } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useSavePlot } from '../api/mutations'
import type { FarmFormOptions, Plot } from '../api/queries'
import { plotSchema, type PlotFormValues } from '../schemas/farmSchemas'
import { errorText, saveProblem } from './farmText'
import styles from './FarmForms.module.css'
import { PlotAreaFields } from './PlotAreaFields'
import { PlotConditionFields } from './PlotConditionFields'
import { conditionsFrom } from './plotConditions'
import { PlotLocationFields } from './PlotLocationFields'

/** Which form field shows a problem the server found */
const FIELDS: Record<string, keyof PlotFormValues> = {
  name: 'name',
  areaValue: 'areaValue',
  areaUnitCode: 'areaUnitCode',
  'measurements.length': 'length',
  'measurements.width': 'width',
  'measurements.unit': 'lengthUnit',
  'location.latitude': 'latitude',
  'location.longitude': 'longitude',
  'conditions.soilType': 'soilType',
  'conditions.irrigation': 'irrigation',
  'conditions.waterSource': 'waterSource',
}

type PlotFormProps = {
  /** The farm a new plot goes on */
  farmId: number
  /** The plot to change, or undefined for a new one */
  plot?: Plot
  lists: FarmFormOptions | undefined
  listsUnavailable: boolean
  onDone: () => void
}

/**
 * Add a plot to a farm, or change its name, area (ATC-010, ATC-012), place (ATC-011) and its soil
 * and water (ATC-014).
 */
export function PlotForm({
  farmId,
  plot,
  lists,
  listsUnavailable,
  onDone,
}: Readonly<PlotFormProps>) {
  const { t } = useTranslation('farms')
  const savePlot = useSavePlot()
  const [problem, setProblem] = useState<'notFound' | 'saveFailed'>()
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    setValue,
    trigger,
    control,
    formState: { errors },
  } = useForm<PlotFormValues>({
    resolver: zodResolver(plotSchema),
    defaultValues: {
      name: plot?.name ?? '',
      areaMethod: plot?.areaMethod ?? 'ENTERED',
      areaValue: plot?.areaValue === undefined ? '' : String(plot.areaValue),
      length: String(plot?.measurements?.length ?? ''),
      width: String(plot?.measurements?.width ?? ''),
      lengthUnit: plot?.measurements?.unit ?? 'METRE',
      // Acre is what most farmers use, so a new plot starts with it
      areaUnitCode: plot?.areaUnitCode ?? 'ACRE',
      latitude: String(plot?.location?.latitude ?? ''),
      longitude: String(plot?.location?.longitude ?? ''),
      soilType: plot?.conditions?.soilType ?? '',
      irrigation: plot?.conditions?.irrigation ?? '',
      waterSource: plot?.conditions?.waterSource ?? '',
    },
  })
  const [latitude, longitude] = useWatch({ control, name: ['latitude', 'longitude'] })

  const onSubmit = handleSubmit((values) => {
    setProblem(undefined)
    const details = {
      name: values.name.trim(),
      // One or the other: the server calculates the area from a length and a width
      ...(values.areaMethod === 'ENTERED'
        ? { areaValue: Number(values.areaValue) }
        : {
            measurements: {
              length: Number(values.length),
              width: Number(values.width),
              unit: values.lengthUnit,
            },
          }),
      areaUnitCode: values.areaUnitCode,
      // Left out when empty; the server then saves the plot without a place
      location:
        values.latitude.trim() === ''
          ? undefined
          : { latitude: Number(values.latitude), longitude: Number(values.longitude) },
      conditions: conditionsFrom(values),
    }
    savePlot.mutate(plot?.id === undefined ? { farmId, ...details } : { id: plot.id, ...details }, {
      onSuccess: onDone,
      onError: (error) => {
        const found = saveProblem(error)
        if (found.kind === 'nameTaken') {
          markRefusedFields({ setError, getFieldState }, ['name'], 'plotNameTaken')
        } else if (found.kind === 'fields') {
          // The server only refuses the unit of a calculated area when the number does not fit it
          const misfit = values.areaMethod === 'LENGTH_WIDTH' ? FIELDS.areaUnitCode : undefined
          markRefusedFields(
            { setError, getFieldState },
            found.fields.map((field) => FIELDS[field] ?? 'name'),
            (name) => (name === misfit ? 'unitDoesNotFit' : 'serverInvalid'),
          )
        } else {
          setProblem(found.key)
        }
      },
    })
  })

  return (
    <Card title={plot ? t('plotForm.editTitle') : t('plotForm.newTitle')} className={styles.card}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <Input
          label={t('plotForm.name')}
          hint={t('plotForm.nameHint')}
          autoComplete="off"
          maxLength={100}
          error={errorText(t, errors.name?.message)}
          {...register('name')}
        />
        <PlotAreaFields
          lists={lists}
          listsUnavailable={listsUnavailable}
          currentUnitCode={plot?.areaUnitCode}
          register={register}
          control={control}
          errors={errors}
        />
        <PlotLocationFields
          latitude={latitude}
          longitude={longitude}
          register={register}
          setValue={setValue}
          trigger={trigger}
          errors={errors}
        />
        <PlotConditionFields register={register} errors={errors} />
        {problem && <Alert tone="error">{t(`errors.${problem}`)}</Alert>}
        <div className={styles.buttons}>
          <Button type="submit" disabled={listsUnavailable || savePlot.isPending}>
            {savePlot.isPending ? t('plotForm.saving') : t('plotForm.save')}
          </Button>
          <Button variant="secondary" onClick={onDone} disabled={savePlot.isPending}>
            {t('plotForm.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  )
}
