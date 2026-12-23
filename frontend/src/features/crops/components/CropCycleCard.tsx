import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Button, Card, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CropCycle } from '../api/queries'
import { ActivityPanel } from './ActivityPanel'
import styles from './CropCycleCard.module.css'
import { formatQuantity } from '../../../lib/quantity'
import { ExpensePanel } from './ExpensePanel'
import { HarvestPanel } from './HarvestPanel'
import { StagePanel } from './StagePanel'

type CropCycleCardProps = { cycle: CropCycle; onEdit: () => void }

/** One crop on one plot, with its stage, dates and expected harvest (ATC-016 to ATC-022). */
export function CropCycleCard({ cycle, onEdit }: Readonly<CropCycleCardProps>) {
  const { t, i18n } = useTranslation('crops')
  const language = i18n.language
  const [panel, setPanel] = useState<'stage' | 'activities' | 'expenses' | 'harvests'>()
  const closePanel = () => setPanel(undefined)
  const active = cycle.status === 'ACTIVE'
  const details = [
    cycle.plotName,
    nameIn(cycle.variety, language),
    cycle.season && t(`season.${cycle.season}`),
  ].filter(Boolean)

  const facts = [
    { label: t('cycle.plantingDate'), value: formatReportDate(cycle.plantingDate ?? '') },
    {
      label: t('cycle.expectedHarvestDate'),
      value: formatReportDate(cycle.expectedHarvestDate ?? ''),
    },
    // Labelled as expected, so it is not read as an actual harvest (ATC-021)
    ...(cycle.plannedQuantity == null
      ? []
      : [
          {
            label: t('card.planned'),
            value: `${formatQuantity(cycle.plannedQuantity)} ${nameIn(cycle.plannedUnit, language)}`,
          },
        ]),
  ]

  return (
    <Card
      title={nameIn(cycle.crop, language)}
      action={
        <Badge tone={active ? 'green' : 'neutral'}>
          {cycle.status === 'ABANDONED'
            ? t('card.abandoned')
            : t(`stage.${cycle.currentStage ?? 'LAND_PREP'}`)}
        </Badge>
      }
      className={styles.card}
    >
      <p className={styles.details}>{details.join(' · ')}</p>
      <Tile>
        <dl className={styles.facts}>
          {facts.map((fact) => (
            <div key={fact.label}>
              <dt>{fact.label}</dt>
              <dd>{fact.value}</dd>
            </div>
          ))}
        </dl>
      </Tile>
      {cycle.notes && <p className={styles.notes}>{cycle.notes}</p>}
      {panel === 'stage' && <StagePanel cycle={cycle} onClose={closePanel} />}
      {panel === 'activities' && <ActivityPanel cycle={cycle} onClose={closePanel} />}
      {panel === 'expenses' && <ExpensePanel cycle={cycle} onClose={closePanel} />}
      {panel === 'harvests' && <HarvestPanel cycle={cycle} onClose={closePanel} />}
      {!panel && (
        <div className={styles.buttons}>
          <Button variant="secondary" onClick={() => setPanel('stage')}>
            {active ? t('stage.change') : t('stage.history')}
          </Button>
          <Button variant="secondary" onClick={() => setPanel('activities')}>
            {t('activity.title')}
          </Button>
          <Button variant="secondary" onClick={() => setPanel('expenses')}>
            {t('expense.title')}
          </Button>
          <Button variant="secondary" onClick={() => setPanel('harvests')}>
            {t('harvest.title')}
          </Button>
          <Link to={`/farm/calendar?crop=${String(cycle.id)}`} className={styles.link}>
            {t('card.timeline')}
          </Link>
          {active && (
            <Button variant="secondary" onClick={onEdit}>
              {t('card.edit')}
            </Button>
          )}
        </div>
      )}
    </Card>
  )
}
