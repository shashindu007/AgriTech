// Form rules for a report (ATC-062). The server checks the same rules. Each message is a key in
// marketplace.json (reportForm.error.*).
import { z } from 'zod'

export const REPORT_SUBJECTS = ['LISTING', 'SELLER'] as const
export const REPORT_REASONS = ['FAKE', 'MISLEADING', 'ABUSE', 'QUALITY_DISPUTE', 'OTHER'] as const
export const REPORT_DETAILS_MAX = 1000

export type ReportErrorKey = 'reasonRequired' | 'detailsRequired' | 'detailsTooLong'

const message = (key: ReportErrorKey) => ({ message: key })

export const reportSchema = z
  .object({
    subject: z.enum(REPORT_SUBJECTS),
    reason: z.enum(REPORT_REASONS, message('reasonRequired')),
    details: z.string().trim().max(REPORT_DETAILS_MAX, message('detailsTooLong')),
  })
  .refine(({ reason, details }) => reason !== 'OTHER' || details !== '', {
    ...message('detailsRequired'),
    path: ['details'],
  })

export type ReportValues = z.infer<typeof reportSchema>
