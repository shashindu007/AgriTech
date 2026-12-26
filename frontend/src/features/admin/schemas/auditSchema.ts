// Form rules of the audit search (ATC-097). Each message is a key in admin.json (auditLog.error.*).
import { z } from 'zod'

export type AuditErrorKey = 'number' | 'daysReversed'

const optionalId = z
  .string()
  .trim()
  .refine((value) => value === '' || /^[1-9]\d{0,17}$/.test(value), { message: 'number' })

export const auditSearchSchema = z
  .object({
    action: z.string(),
    entity: z.string(),
    entityId: optionalId,
    actorId: optionalId,
    from: z.string(),
    to: z.string(),
  })
  // yyyy-mm-dd sorts as text in date order
  .refine(({ from, to }) => !from || !to || to >= from, { message: 'daysReversed', path: ['to'] })

export type AuditSearchValues = z.infer<typeof auditSearchSchema>
