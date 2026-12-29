import { useTranslation } from 'react-i18next'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Button, Card } from '../../../components/ui'
import type { Farm, FarmFormOptions, Plot } from '../api/queries'
import { districtName } from './farmText'
import styles from './FarmCard.module.css'
import { PlotForm } from './PlotForm'
import { PlotRow } from './PlotRow'

/** What the farm card is showing a form for: a new plot, one plot, or nothing. */
export type PlotEditing = { plotId?: number } | undefined

type FarmCardProps = {
  farm: Farm
  plots: Plot[]
  lists: FarmFormOptions | undefined
  listsUnavailable: boolean
  plotEditing: PlotEditing
  onEditFarm: () => void
  onEditPlot: (editing: PlotEditing) => void
}

/** One farm with its plots (ATC-010). Plots are added and changed inside the card. */
export function FarmCard({
  farm,
  plots,
  lists,
  listsUnavailable,
  plotEditing,
  onEditFarm,
  onEditPlot,
}: Readonly<FarmCardProps>) {
  const { t, i18n } = useTranslation('farms')
  const farmId = farm.id ?? 0
  const details = [
    districtName(lists, farm.districtId, i18n.language),
    farm.village,
    t('farm.plots', { count: plots.length }),
  ].filter(Boolean)

  const addingPlot = plotEditing !== undefined && plotEditing.plotId === undefined

  const form = (plot?: Plot) => (
    <PlotForm
      farmId={farmId}
      plot={plot}
      lists={lists}
      listsUnavailable={listsUnavailable}
      onDone={() => onEditPlot(undefined)}
    />
  )

  return (
    <Card
      title={farm.name}
      action={
        <Button variant="secondary" onClick={onEditFarm}>
          {t('farm.edit')}
        </Button>
      }
      className={styles.card}
    >
      <p className={styles.details}>{details.join(' · ')}</p>
      {plots.length === 0 && plotEditing === undefined && (
        <p className={styles.noPlots}>{t('farm.noPlots')}</p>
      )}
      {/* A removed plot takes the button that was used with it */}
      <FocusBox shown={plots.length} className={styles.plots}>
        {plots.map((plot) => {
          const editingPlot = plotEditing !== undefined && plotEditing.plotId === plot.id
          return (
            <FocusBox key={plot.id} shown={editingPlot}>
              {editingPlot ? (
                form(plot)
              ) : (
                <PlotRow plot={plot} lists={lists} onEdit={() => onEditPlot({ plotId: plot.id })} />
              )}
            </FocusBox>
          )
        })}
      </FocusBox>
      <FocusBox shown={addingPlot}>
        {addingPlot ? (
          form()
        ) : (
          <Button variant="secondary" withIcon onClick={() => onEditPlot({})}>
            {t('farm.addPlot')}
          </Button>
        )}
      </FocusBox>
    </Card>
  )
}
