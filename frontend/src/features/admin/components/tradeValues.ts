// Turns the saved values of a change into lines a person can read (ATC-075).
import type { TFunction } from 'i18next'
import { formatReportDate, formatRupees, formatUpdatedAt } from '../../../lib/format'
import { formatQuantity } from '../../../lib/quantity'
import type { AuditLogEntry } from '../api/auditQueries'

type Translate = TFunction<'admin'>
type Format = (value: unknown, t: Translate, unit: string) => string

const NOTES = ['NONE', 'GIVEN', 'CHANGED'] as const

/** The values that are shown, in this order. Others, such as the status, are in the title. */
const FORMATS = {
  pricePerUnit: (value, _, unit) => `${formatRupees(Number(value))} / ${unit}`,
  quantity: (value, _, unit) => `${formatQuantity(Number(value))} ${unit}`,
  total: (value) => formatRupees(Number(value)),
  expiresAt: (value) => formatUpdatedAt(String(value)),
  collectionDate: (value) => formatReportDate(String(value)),
  notes: (value, t) => {
    const known = NOTES.find((notes) => notes === value)
    return known ? t(`trades.notes.${known}`) : String(value)
  },
} satisfies Record<string, Format>

type Field = keyof typeof FORMATS

export type TradeValue = {
  field: Field
  now: string
  /** Only when the change replaced another value */
  was?: string
}

/** What was saved by one change. The database may write 40 as 40.000, so the texts are compared. */
export function tradeValues(entry: AuditLogEntry, t: Translate, unit: string): TradeValue[] {
  return (Object.keys(FORMATS) as Field[]).flatMap((field) => {
    const show = (value: unknown) =>
      value === undefined || value === null ? undefined : FORMATS[field](value, t, unit)
    const now = show(entry.after?.[field])
    const was = show(entry.before?.[field])
    if (now === undefined) return []
    return [{ field, now, was: was === now ? undefined : was }]
  })
}
