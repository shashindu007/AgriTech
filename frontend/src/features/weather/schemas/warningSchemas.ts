// Form rules for official warnings (ATC-035). The same rules as the server, so most mistakes are
// shown before anything is sent. Each message is a key in weather.json (admin.errors.*).
import { z } from 'zod'
import type { CorrectedWarning, NewWarning } from '../api/mutations'
import type { WarningSeverity } from '../api/queries'
import { toInstant } from '../components/sriLankaTime'

export type WarningErrorKey =
  | 'severityRequired'
  | 'titleRequired'
  | 'titleTooLong'
  | 'messageRequired'
  | 'messageTooLong'
  | 'linkInvalid'
  | 'linkTooLong'
  | 'timeRequired'
  | 'issuedFuture'
  | 'endBeforeIssue'
  | 'endPast'
  | 'districtsRequired'
  | 'reasonRequired'
  | 'reasonTooLong'
  | 'serverInvalid'

const message = (key: WarningErrorKey) => ({ message: key })

/** From least to most serious. */
export const SEVERITIES = [
  'ADVISORY',
  'WATCH',
  'WARNING',
] as const satisfies readonly WarningSeverity[]

const WEB_LINK = /^https?:\/\/\S+$/

const title = z.string().trim().min(1, message('titleRequired')).max(200, message('titleTooLong'))
const text = z
  .string()
  .trim()
  .min(1, message('messageRequired'))
  .max(4000, message('messageTooLong'))
const reason = z
  .string()
  .trim()
  .min(1, message('reasonRequired'))
  .max(500, message('reasonTooLong'))

export const endSchema = z.object({ reason })

export type EndValues = z.infer<typeof endSchema>

/** @param correcting a correction needs a reason, a new warning does not */
export function warningSchema(correcting: boolean) {
  return z
    .object({
      severity: z.string().min(1, message('severityRequired')),
      titleEn: title,
      titleSi: title,
      messageEn: text,
      messageSi: text,
      sourceUrl: z
        .string()
        .trim()
        .max(500, message('linkTooLong'))
        .refine((link) => link === '' || WEB_LINK.test(link), message('linkInvalid')),
      // Typed in Sri Lanka time: "2026-12-22T10:00"
      issuedAt: z.string().min(1, message('timeRequired')),
      validUntil: z.string().min(1, message('timeRequired')),
      districtIds: z.array(z.string()).min(1, message('districtsRequired')),
      reason: correcting ? reason : z.string(),
    })
    .superRefine(({ issuedAt, validUntil }, context) => {
      const wrong = (path: 'issuedAt' | 'validUntil', key: WarningErrorKey) =>
        context.addIssue({ code: 'custom', path: [path], message: key })
      const now = new Date().toISOString()
      if (issuedAt && toInstant(issuedAt) > now) {
        wrong('issuedAt', 'issuedFuture')
      }
      if (issuedAt && validUntil && validUntil <= issuedAt) {
        wrong('validUntil', 'endBeforeIssue')
      } else if (validUntil && toInstant(validUntil) <= now) {
        wrong('validUntil', 'endPast')
      }
    })
}

export type WarningValues = z.infer<ReturnType<typeof warningSchema>>

/** The checked form as the server wants it. */
export function toNewWarning(values: WarningValues): NewWarning {
  return {
    severity: values.severity as WarningSeverity,
    titleEn: values.titleEn,
    titleSi: values.titleSi,
    messageEn: values.messageEn,
    messageSi: values.messageSi,
    sourceUrl: values.sourceUrl || null,
    issuedAt: toInstant(values.issuedAt),
    validUntil: toInstant(values.validUntil),
    districtIds: values.districtIds.map(Number),
  }
}

export function toCorrectedWarning(values: WarningValues): CorrectedWarning {
  return { ...toNewWarning(values), reason: values.reason }
}
