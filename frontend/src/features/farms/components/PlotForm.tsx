import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Card, Input, Select } from '../../../components/ui'
import { useSavePlot } from '../api/mutations'
import type { FarmFormOptions, Plot } from '../api/queries'
import { plotSchema, type PlotFormValues } from '../schemas/farmSchemas'
import { errorText, saveProblem } from './farmText'
import styles from './FarmForms.module.css'

const FIELDS = ['name', 'areaValue', 'areaUnitCode'] as const

type PlotFormProps = {
  /** The farm a new plot goes on */
  farmId: number
  /** The plot to change, or undefined for a new one */
  plot?: Plot
  lists: FarmFormOptions | undefined
  listsUnavailable: boolean
  onDone: () => void
}

/** Add a plot to a farm, or change its name and area (ATC-010). */
export function PlotForm({
  farmId,
  plot,
  lists,
  listsUnavailable,
  onDone,
}: Readonly<PlotFormProps>) {
  const { t, i18n } = useTranslation('farms')
  const savePlot = useSavePlot()
  const [problem, setProblem] = useState<'notFound' | 'saveFailed'>()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<PlotFormValues>({
    resolver: zodResolver(plotSchema),
    defaultValues: {
      name: plot?.name ?? '',
      areaValue: plot?.areaValue === undefined ? '' : String(plot.areaValue),
      // Acre is what most farmers use, so a new plot starts with it
      areaUnitCode: plot?.areaUnitCode ?? 'ACRE',
    },
  })

  const onSubmit = handleSubmit((values) => {
    setProblem(undefined)
    const details = {
      name: values.name.trim(),
      areaValue: Number(values.areaValue.trim()),
      areaUnitCode: values.areaUnitCode,
    }
    savePlot.mutate(plot?.id === undefined ? { farmId, ...details } : { id: plot.id, ...details }, {
      onSuccess: onDone,
      onError: (error) => {
        const found = saveProblem(error)
        if (found.kind === 'nameTaken') {
          setError('name', { message: 'plotNameTaken' })
        } else if (found.kind === 'fields') {
          for (const field of found.fields) {
            const name = FIELDS.find((known) => known === field) ?? 'name'
            setError(name, { message: 'serverInvalid' })
          }
        } else {
          setProblem(found.key)
        }
      },
    })
  })

  return (
    <Card title={plot ? t('plotForm.editTitle') : t('plotForm.newTitle')} className={styles.card}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <div className={styles.fields}>
          <Input
            label={t('plotForm.name')}
            hint={t('plotForm.nameHint')}
            autoComplete="off"
            maxLength={100}
            error={errorText(t, errors.name?.message)}
            {...register('name')}
          />
          <Input
            label={t('plotForm.area')}
            hint={t('plotForm.areaHint')}
            inputMode="decimal"
            autoComplete="off"
            error={errorText(t, errors.areaValue?.message)}
            {...register('areaValue')}
          />
          <Select
            label={t('plotForm.unit')}
            disabled={listsUnavailable}
            error={errorText(t, errors.areaUnitCode?.message)}
            {...register('areaUnitCode')}
          >
            <option value="">{t('plotForm.choose')}</option>
            {(lists?.areaUnits ?? [])
              .filter((unit) => unit.active !== false || unit.code === plot?.areaUnitCode)
              .map((unit) => (
                <option key={unit.code} value={unit.code}>
                  {(i18n.language === 'si' && unit.nameSi) || unit.nameEn}
                </option>
              ))}
          </Select>
        </div>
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
