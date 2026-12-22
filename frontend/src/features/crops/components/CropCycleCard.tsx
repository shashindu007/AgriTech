import { useTranslation } from 'react-i18next'
import { Badge, Button, Card, Tile } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CropCycle } from '../api/queries'
import styles from './CropCycleCard.module.css'

/** 1250.5 -> "1,250.5", the same in every language */
const formatQuantity = (value: number) =>
  value.toLocaleString('en-LK', { maximumFractionDigits: 3 })

type CropCycleCardProps = { cycle: CropCycle; onEdit: () => void }

/** One crop on one plot, with its stage, dates and planned quantity (ATC-016). */
export function CropCycleCard({ cycle, onEdit }: Readonly<CropCycleCardProps>) {
  const { t, i18n } = useTranslation('crops')
  const language = i18n.language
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
    // A plan, never shown as a harvest (ATC-021)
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
      {active && (
        <Button variant="secondary" className={styles.edit} onClick={onEdit}>
          {t('card.edit')}
        </Button>
      )}
    </Card>
  )
}
