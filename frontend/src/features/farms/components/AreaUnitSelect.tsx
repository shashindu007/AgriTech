import { useTranslation } from 'react-i18next'
import { Select } from '../../../components/ui'
import { usePreferencesStore } from '../../../stores/preferences'
import type { FarmFormOptions } from '../api/queries'
import { unitName } from './farmText'

/** The unit for every area on the website (ATC-013). It only changes what is shown, never a plot. */
export function AreaUnitSelect({ lists }: Readonly<{ lists: FarmFormOptions }>) {
  const { t, i18n } = useTranslation('farms')
  const { areaUnit, setAreaUnit } = usePreferencesStore()
  const units = (lists.areaUnits ?? []).filter(
    (unit) => unit.active !== false || unit.code === areaUnit,
  )
  const known = units.some((unit) => unit.code === areaUnit)

  return (
    <Select
      label={t('page.areaUnit')}
      value={known ? areaUnit : ''}
      onChange={(event) => setAreaUnit(event.target.value)}
    >
      <option value="">{t('page.areaAsEntered')}</option>
      {units.map((unit) => (
        <option key={unit.code} value={unit.code}>
          {unitName(lists, unit.code, i18n.language)}
        </option>
      ))}
    </Select>
  )
}
