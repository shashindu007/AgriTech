import { useWatch, type Control, type FieldErrors, type UseFormRegister } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Input, Select } from '../../../components/ui'
import { formatArea, fromSquareMetres, rectangleSquareMetres } from '../../../lib/area'
import type { FarmFormOptions } from '../api/queries'
import { lengthProblem, type PlotFormValues } from '../schemas/farmSchemas'
import { errorText, unitName } from './farmText'
import styles from './FarmForms.module.css'

type PlotAreaFieldsProps = {
  lists: FarmFormOptions | undefined
  listsUnavailable: boolean
  /** The unit the plot has now, offered even when it was deactivated later */
  currentUnitCode: string | undefined
  register: UseFormRegister<PlotFormValues>
  control: Control<PlotFormValues>
  errors: FieldErrors<PlotFormValues>
}

/**
 * The area of a plot: typed, or worked out from a length and a width (ATC-012). The area shown
 * here for a length and width is a preview; the server calculates the one that is saved.
 */
export function PlotAreaFields({
  lists,
  listsUnavailable,
  currentUnitCode,
  register,
  control,
  errors,
}: Readonly<PlotAreaFieldsProps>) {
  const { t, i18n } = useTranslation('farms')
  const [method, length, width, lengthUnit, unitCode] = useWatch({
    control,
    name: ['areaMethod', 'length', 'width', 'lengthUnit', 'areaUnitCode'],
  })
  const measured = method === 'LENGTH_WIDTH'
  const toSquareMetres = lists?.areaUnits?.find((unit) => unit.code === unitCode)?.toSquareMetres
  const ready = measured && !lengthProblem(length) && !lengthProblem(width) && toSquareMetres

  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{t('plotForm.areaGroup')}</legend>
      <Select label={t('plotForm.method')} {...register('areaMethod')}>
        <option value="ENTERED">{t('plotForm.methodEntered')}</option>
        <option value="LENGTH_WIDTH">{t('plotForm.methodLengthWidth')}</option>
      </Select>
      <div className={styles.pair}>
        {measured ? (
          <>
            <Input
              key="length"
              label={t('plotForm.length')}
              inputMode="decimal"
              autoComplete="off"
              error={errorText(t, errors.length?.message)}
              {...register('length')}
            />
            <Input
              key="width"
              label={t('plotForm.width')}
              inputMode="decimal"
              autoComplete="off"
              error={errorText(t, errors.width?.message)}
              {...register('width')}
            />
            <Select label={t('plotForm.lengthUnit')} {...register('lengthUnit')}>
              <option value="METRE">{t('plotForm.metre')}</option>
              <option value="FOOT">{t('plotForm.foot')}</option>
            </Select>
          </>
        ) : (
          <Input
            key="area"
            label={t('plotForm.area')}
            hint={t('plotForm.areaHint')}
            inputMode="decimal"
            autoComplete="off"
            error={errorText(t, errors.areaValue?.message)}
            {...register('areaValue')}
          />
        )}
        <Select
          key="unit"
          label={measured ? t('plotForm.showIn') : t('plotForm.unit')}
          disabled={listsUnavailable}
          error={errorText(t, errors.areaUnitCode?.message)}
          {...register('areaUnitCode')}
        >
          <option value="">{t('plotForm.choose')}</option>
          {(lists?.areaUnits ?? [])
            .filter((unit) => unit.active !== false || unit.code === currentUnitCode)
            .map((unit) => (
              <option key={unit.code} value={unit.code}>
                {unitName(lists, unit.code, i18n.language)}
              </option>
            ))}
        </Select>
      </div>
      {measured && (
        <p className={styles.preview} role="status">
          {ready
            ? t('plotForm.estimate', {
                area: t('plot.area', {
                  value: formatArea(
                    fromSquareMetres(
                      rectangleSquareMetres(Number(length), Number(width), lengthUnit),
                      toSquareMetres,
                    ),
                  ),
                  unit: unitName(lists, unitCode, i18n.language),
                }),
              })
            : t('plotForm.estimateHint')}
        </p>
      )}
    </fieldset>
  )
}
