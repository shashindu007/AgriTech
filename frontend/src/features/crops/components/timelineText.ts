import type { TFunction } from 'i18next'
import { formatReportDate, formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn, type TranslatedNames } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { CropCycle } from '../api/queries'
import type { TimelineItem } from '../api/timelineQueries'
import { repeatText } from './reminderText'

export type TimelineT = TFunction<['timeline', 'crops', 'reminders']>

/** A line of the details. Without a label the text explains itself. */
export type Detail = { label?: string; text: string }

/** The same after every reload, so an open entry stays open. */
export function keyOf(item: TimelineItem): string {
  const record = item.activity ?? item.harvest ?? item.expense ?? item.reminder
  return [item.kind, record?.id ?? item.cropCycleId, record ? '' : (item.time ?? item.date)].join(
    ':',
  )
}

export const isLate = (item: TimelineItem, now: number) =>
  item.reminder?.status === 'OPEN' && Date.parse(item.time ?? '') < now

/** "Beans · Local · North Field", or "" without a place. */
export const placeOfItem = (item: TimelineItem, language: string) =>
  [nameIn(item.crop, language), nameIn(item.variety, language), item.plotName]
    .filter(Boolean)
    .join(' · ')

/** What it is, in a few words: "Weeding", "Growing", "Expected harvest (not actual)". */
export function titleOf(item: TimelineItem, t: TimelineT): string {
  switch (item.kind) {
    case 'STAGE_CHANGE':
      return t(`crops:stage.${item.stage ?? 'LAND_PREP'}`)
    case 'ACTIVITY':
      return t(`crops:activity.${item.activity?.activityType ?? 'OTHER'}`)
    case 'HARVEST':
      return t('crops:harvest.actualLabel')
    case 'EXPENSE':
      return t(`crops:expense.${item.expense?.category ?? 'OTHER'}`)
    case 'EXPECTED_HARVEST':
      return t('crops:card.planned')
    case 'REMINDER':
      return item.reminder?.title ?? t(`reminders:type.${item.reminder?.reminderType ?? 'OTHER'}`)
    default:
      return t('crops:cycle.plantingDate')
  }
}

const amount = (
  value: number | null | undefined,
  unit: TranslatedNames | null | undefined,
  language: string,
) => (value == null ? undefined : `${formatQuantity(value)} ${nameIn(unit, language)}`)

/** Leaves out what the farmer did not write down. */
const written = (rows: { label?: string; text: string | null | undefined }[]): Detail[] =>
  rows.flatMap(({ label, text }) => (text ? [{ label, text }] : []))

function planDetails(cycle: CropCycle, t: TimelineT, language: string) {
  return written([
    { label: t('crops:cycle.plantingDate'), text: formatReportDate(cycle.plantingDate ?? '') },
    {
      label: t('crops:cycle.expectedHarvestDate'),
      text: formatReportDate(cycle.expectedHarvestDate ?? ''),
    },
    {
      label: t('crops:card.planned'),
      text: amount(cycle.plannedQuantity, cycle.plannedUnit, language),
    },
    { label: t('details.notes'), text: cycle.notes },
  ])
}

/**
 * Everything that is saved about an entry.
 * @param reminderT the texts of the reminders
 */
export function detailsOf(
  item: TimelineItem,
  t: TimelineT,
  reminderT: TFunction<'reminders'>,
  language: string,
): Detail[] {
  const { activity, harvest, expense, reminder, cycle } = item
  if (cycle) return planDetails(cycle, t, language)
  if (activity) {
    const used = activity.fertilizer
    return written([
      {
        label: t('details.water'),
        text: amount(activity.waterAmount, activity.waterUnit, language),
      },
      { label: t('crops:fertilizer.product'), text: used?.productName },
      { label: t('crops:fertilizer.quantity'), text: amount(used?.quantity, used?.unit, language) },
      { label: t('details.cost'), text: used?.costLkr == null ? '' : formatRupees(used.costLkr) },
      { label: t('details.notes'), text: activity.notes },
    ])
  }
  if (harvest) {
    return written([
      {
        label: t('crops:harvest.quantity'),
        text: amount(harvest.quantity, harvest.unit, language),
      },
      { label: t('details.grade'), text: harvest.gradeCode },
      { label: t('details.lost'), text: amount(harvest.lossQuantity, harvest.unit, language) },
      { label: t('details.lossReason'), text: harvest.lossReason },
      { label: t('details.notes'), text: harvest.notes },
    ])
  }
  if (expense) {
    return written([
      { label: t('details.cost'), text: formatRupees(expense.amountLkr ?? 0) },
      { label: t('details.notes'), text: expense.description },
    ])
  }
  if (reminder) {
    const type = t(`reminders:type.${reminder.reminderType ?? 'OTHER'}`)
    return written([
      { text: reminder.title && reminder.reminderType !== 'OTHER' ? type : '' },
      { label: t('reminders:form.repeat'), text: repeatText(reminder, reminderT) },
      { text: isForWholePlot(item) ? t('details.wholePlot') : '' },
    ])
  }
  return written([{ label: t('details.changed'), text: formatUpdatedAt(item.time ?? '') }])
}

/** A reminder for a plot is about every crop on it. */
export const isForWholePlot = ({ reminder }: TimelineItem) =>
  reminder != null && reminder.cropCycleId == null && reminder.plotId != null
