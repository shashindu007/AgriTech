import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Alert, Button, Tile } from '../../../components/ui'
import { useArchivePlot } from '../api/mutations'
import type { FarmFormOptions, Plot } from '../api/queries'
import { areaInUnit, formatArea } from '../../../lib/area'
import { usePreferencesStore } from '../../../stores/preferences'
import { messageKey, unitName } from './farmText'
import { PlotHistory } from './PlotHistory'
import styles from './FarmCard.module.css'

type PlotRowProps = {
  plot: Plot
  lists: FarmFormOptions | undefined
  onEdit: () => void
}

/**
 * One plot: its name, its area in the chosen unit (ATC-013) and in square metres, how the area
 * was found (ATC-012), whether its place is saved, and its soil and water (ATC-014). Removing asks
 * first, on the row itself, because the plot then leaves every list. Its history (ATC-015) opens
 * under it.
 */
export function PlotRow({ plot, lists, onEdit }: Readonly<PlotRowProps>) {
  const { t, i18n } = useTranslation('farms')
  const displayUnit = usePreferencesStore((state) => state.areaUnit)
  const shown = areaInUnit(plot, displayUnit, lists?.areaUnits)
  const areaText = (value: number | undefined, unitCode: string | undefined) =>
    t('plot.area', {
      value: formatArea(value),
      unit: unitName(lists, unitCode, i18n.language),
    })
  // Only what the farmer chose (ATC-014); "not sure" shows nothing
  const { soilType, irrigation, waterSource } = plot.conditions ?? {}
  const conditions = [
    soilType && t('plot.soilType', { value: t(`soilType.${soilType}`) }),
    irrigation && t('plot.irrigation', { value: t(`irrigation.${irrigation}`) }),
    waterSource && t('plot.waterSource', { value: t(`waterSource.${waterSource}`) }),
  ].filter((text) => !!text)
  const archive = useArchivePlot()
  const [confirming, setConfirming] = useState(false)
  const [showHistory, setShowHistory] = useState(false)

  return (
    <Tile className={styles.plot}>
      <div className={styles.plotText}>
        <p className={styles.plotName}>{plot.name}</p>
        <p className={styles.plotArea}>
          {areaText(shown.value, shown.unitCode)}
          <span className={styles.squareMetres}>
            {t('plot.squareMetres', { value: formatArea(plot.areaSqM) })}
          </span>
        </p>
        <p className={styles.plotMethod}>
          {plot.measurements
            ? t(plot.measurements.unit === 'FOOT' ? 'plot.estimatedFeet' : 'plot.estimatedMetres', {
                length: formatArea(plot.measurements.length),
                width: formatArea(plot.measurements.width),
              })
            : shown.converted
              ? t('plot.enteredAs', { area: areaText(plot.areaValue, plot.areaUnitCode) })
              : t('plot.entered')}
        </p>
        {plot.location && <p className={styles.plotArea}>{t('plot.locationSaved')}</p>}
        {conditions.length > 0 && (
          <p className={styles.plotArea}>
            {conditions.map((text) => (
              <span key={text}>{text}</span>
            ))}
          </p>
        )}
      </div>
      <FocusBox shown={confirming} className={confirming ? styles.confirm : styles.buttons}>
        {confirming ? (
          <>
            <p className={styles.confirmText}>{t('plot.confirmRemove', { name: plot.name })}</p>
            <div className={styles.buttons}>
              <Button
                onClick={() =>
                  archive.mutate(plot.id ?? 0, { onSuccess: () => setConfirming(false) })
                }
                disabled={archive.isPending}
              >
                {archive.isPending ? t('plot.removing') : t('plot.confirmYes')}
              </Button>
              <Button
                variant="secondary"
                onClick={() => setConfirming(false)}
                disabled={archive.isPending}
              >
                {t('plot.confirmNo')}
              </Button>
            </div>
            {archive.isError && (
              <Alert tone="error">{t(`errors.${messageKey(archive.error)}`)}</Alert>
            )}
          </>
        ) : (
          <>
            <Button variant="secondary" onClick={onEdit}>
              {t('plot.edit')}
            </Button>
            <Button
              variant="secondary"
              aria-expanded={showHistory}
              onClick={() => setShowHistory((open) => !open)}
            >
              {showHistory ? t('history.hide') : t('history.show')}
            </Button>
            <Button variant="secondary" onClick={() => setConfirming(true)}>
              {t('plot.remove')}
            </Button>
          </>
        )}
      </FocusBox>
      {showHistory && plot.id !== undefined && (
        <PlotHistory plotId={plot.id} plotName={plot.name ?? ''} lists={lists} />
      )}
    </Tile>
  )
}
