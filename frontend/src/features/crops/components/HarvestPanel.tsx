import { useTranslation } from 'react-i18next'
import { nameIn } from '../../../lib/names'
import { useRecordHarvest } from '../api/mutations'
import { useHarvests, type CropCycle, type Harvest } from '../api/queries'
import { HarvestForm } from './HarvestForm'
import { formatQuantity } from '../../../lib/quantity'
import { RecordPanel } from './RecordPanel'

type HarvestPanelProps = { cycle: CropCycle; onClose: () => void }

/**
 * The actual harvests of a crop, and a form to add more (ATC-022). The expected harvest stays in
 * the crop card above, with its own label.
 */
export function HarvestPanel({ cycle, onClose }: Readonly<HarvestPanelProps>) {
  const { t, i18n } = useTranslation('crops')
  const id = cycle.id ?? 0
  const harvests = useHarvests(id)
  const save = useRecordHarvest(id)

  /** "450 Kilogram · Grade A" */
  const amount = ({ quantity, unit, gradeCode }: Harvest) =>
    [
      `${formatQuantity(quantity ?? 0)} ${nameIn(unit, i18n.language)}`,
      gradeCode && t('harvest.gradeCode', { code: gradeCode }),
    ]
      .filter(Boolean)
      .join(' · ')

  /** "Lost: 20 Kilogram · Rain"; either part may be missing */
  const loss = ({ lossQuantity, lossReason, unit }: Harvest) => {
    const parts = [
      lossQuantity != null && `${formatQuantity(lossQuantity)} ${nameIn(unit, i18n.language)}`,
      lossReason,
    ].filter(Boolean)
    return parts.length > 0 && t('harvest.lost', { loss: parts.join(' · ') })
  }

  const rows = harvests.data?.map((harvest) => ({
    id: harvest.id ?? 0,
    title: t('harvest.actualLabel'),
    date: harvest.harvestDate ?? '',
    lines: [amount(harvest), loss(harvest), harvest.notes].filter(
      (line) => typeof line === 'string',
    ),
  }))

  return (
    <RecordPanel
      texts="harvest"
      rows={rows}
      loadFailed={harvests.isError}
      save={save}
      photos={{ cycleId: id, of: 'harvestId' }}
      active={cycle.status === 'ACTIVE'}
      onClose={onClose}
    >
      <HarvestForm
        // The key empties the form after each save
        key={save.data?.id ?? 'first'}
        cropId={cycle.cropId ?? 0}
        plantingDate={cycle.plantingDate ?? ''}
        onSave={(values) => save.mutate(values)}
        onClose={onClose}
        pending={save.isPending}
      />
    </RecordPanel>
  )
}
