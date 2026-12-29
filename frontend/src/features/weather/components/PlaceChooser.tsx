import { useTranslation } from 'react-i18next'
import { Select } from '../../../components/ui'
import type { Farm, Plot } from '../api/queries'

/** 'plot:7', 'district' or 'map' */
export type PlaceChoice = `plot:${number}` | 'district' | 'map'

type PlaceChooserProps = {
  value: PlaceChoice
  /** Empty for administrators, and for a farmer without plots */
  plots: readonly Plot[]
  farms: readonly Farm[]
  onChange: (choice: PlaceChoice) => void
}

/** One of my plots, a district or a place on the map (ATC-031). */
export function PlaceChooser({ value, plots, farms, onChange }: Readonly<PlaceChooserProps>) {
  const { t } = useTranslation('weather')
  // Two farms can both have a "Plot 1", so the farm is always named
  const nameOf = (plot: Plot) => {
    const farm = farms.find((item) => item.id === plot.farmId)
    return farm ? `${plot.name} (${farm.name})` : plot.name
  }

  return (
    <Select
      label={t('place.choose')}
      value={value}
      onChange={(event) => onChange(event.target.value as PlaceChoice)}
    >
      {plots.length > 0 && (
        <optgroup label={t('place.myPlots')}>
          {plots.map((plot) => (
            <option key={plot.id} value={`plot:${plot.id}`}>
              {nameOf(plot)}
            </option>
          ))}
        </optgroup>
      )}
      <option value="district">{t('place.district')}</option>
      <option value="map">{t('place.onMap')}</option>
    </Select>
  )
}
