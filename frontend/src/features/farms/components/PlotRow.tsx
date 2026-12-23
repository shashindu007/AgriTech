import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Tile } from '../../../components/ui'
import { useArchivePlot } from '../api/mutations'
import type { FarmFormOptions, Plot } from '../api/queries'
import { formatNumber, messageKey, unitName } from './farmText'
import styles from './FarmCard.module.css'

type PlotRowProps = {
  plot: Plot
  lists: FarmFormOptions | undefined
  onEdit: () => void
}

/**
 * One plot: its name, its area as entered and in square metres, and whether its place is saved. Removing asks first, on the
 * row itself, because the plot then leaves every list.
 */
export function PlotRow({ plot, lists, onEdit }: Readonly<PlotRowProps>) {
  const { t, i18n } = useTranslation('farms')
  const archive = useArchivePlot()
  const [confirming, setConfirming] = useState(false)

  return (
    <Tile className={styles.plot}>
      <div className={styles.plotText}>
        <p className={styles.plotName}>{plot.name}</p>
        <p className={styles.plotArea}>
          {t('plot.area', {
            value: formatNumber(plot.areaValue),
            unit: unitName(lists, plot.areaUnitCode, i18n.language),
          })}
          <span className={styles.squareMetres}>
            {t('plot.squareMetres', { value: formatNumber(plot.areaSqM) })}
          </span>
        </p>
        {plot.location && <p className={styles.plotArea}>{t('plot.locationSaved')}</p>}
      </div>
      {confirming ? (
        <div className={styles.confirm}>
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
        </div>
      ) : (
        <div className={styles.buttons}>
          <Button variant="secondary" onClick={onEdit}>
            {t('plot.edit')}
          </Button>
          <Button variant="secondary" onClick={() => setConfirming(true)}>
            {t('plot.remove')}
          </Button>
        </div>
      )}
    </Tile>
  )
}
