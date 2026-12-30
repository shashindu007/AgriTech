import { z } from 'zod'

/** The crops an administrator checked, and where they are written. The same limit as on the server. */
export const approveProductSchema = z
  .object({ cropIds: z.array(z.string()), cropSource: z.string().trim().max(300) })
  .refine(({ cropIds, cropSource }) => cropIds.length === 0 || cropSource !== '', {
    path: ['cropSource'],
  })

export type ApproveProductValues = z.infer<typeof approveProductSchema>
