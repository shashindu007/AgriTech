import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Badge, Button, Card, Tile } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CropCycle, PreviousCrop } from '../api/queries'
import { ActivityPanel } from './ActivityPanel'
import { monthOf } from './calendarDays'
import styles from './CropCycleCard.module.css'
import { formatQuantity } from '../../../lib/quantity'
import { ExpensePanel } from './ExpensePanel'
import { HarvestPanel } from './HarvestPanel'
import { PhotoPanel } from './PhotoPanel'
import { StagePanel } from './StagePanel'

type CropCycleCardProps = {
  /** A previous crop also has the day it was finished, and whether its plot was removed */
  cycle: CropCycle & Pick<PreviousCrop, 'finishedAt' | 'plotRemoved'>
  /** Leave out for a previous crop: its plan cannot change */
  onEdit?: () => void
  /** 3 when the card is below an h2 of the page */
  headingLevel?: 2 | 3
}

/**
 * One crop on one plot, with its stage, dates and expected harvest (ATC-016 to ATC-023). A crop
 * that is not active shows its records without the forms (ATC-025).
 */
export function CropCycleCard({ cycle, onEdit, headingLevel }: Readonly<CropCycleCardProps>) {
  const { t, i18n } = useTranslation('crops')
  const language = i18n.language
  const [panel, setPanel] = useState<'stage' | 'activities' | 'expenses' | 'harvests' | 'photos'>()
  const closePanel = () => setPanel(undefined)
  const active = cycle.status === 'ACTIVE'
  const details = [
    cycle.plotRemoved ? t('card.plotRemoved', { plot: cycle.plotName }) : cycle.plotName,
    nameIn(cycle.variety, language),
    cycle.season && t(`season.${cycle.season}`),
  ].filter(Boolean)

  const facts = [
    { label: t('cycle.plantingDate'), value: formatReportDate(cycle.plantingDate ?? '') },
    {
      label: t('cycle.expectedHarvestDate'),
      value: formatReportDate(cycle.expectedHarvestDate ?? ''),
    },
    ...(cycle.finishedAt
      ? [
          {
            label: t('card.finishedAt'),
            // The day in Sri Lanka, also for a farmer abroad
            value: formatReportDate(todayInSriLanka(new Date(cycle.finishedAt))),
          },
        ]
      : []),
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

  // A finished crop has nothing in this month, so its timeline opens where it starts
  const start = active ? '' : `&month=${monthOf(cycle.plantingDate ?? '')}`

  return (
    <Card
      title={nameIn(cycle.crop, language)}
      headingLevel={headingLevel}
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
      {panel === 'photos' && <PhotoPanel cycle={cycle} onClose={closePanel} />}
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
          <Button variant="secondary" onClick={() => setPanel('photos')}>
            {t('photo.title')}
          </Button>
          {/* The calendar has only plots in use */}
          {!cycle.plotRemoved && (
            <Link to={`/farm/calendar?crop=${String(cycle.id)}${start}`} className={styles.link}>
              {t('card.timeline')}
            </Link>
          )}
          {active && onEdit && (
            <Button variant="secondary" onClick={onEdit}>
              {t('card.edit')}
            </Button>
          )}
        </div>
      )}
    </Card>
  )
}
