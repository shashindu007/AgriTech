// Form rules for farms and plots (ATC-010). The same rules as the server, so most mistakes are
// shown before anything is sent. Each message is a key in farms.json (errors.*).
import { z } from 'zod'

export type ErrorKey =
  | 'nameRequired'
  | 'nameTooLong'
  | 'districtRequired'
  | 'villageTooLong'
  | 'areaRequired'
  | 'areaAboveZero'
  | 'areaTooLarge'
  | 'areaDecimals'
  | 'unitRequired'
  | 'farmNameTaken'
  | 'plotNameTaken'
  | 'serverInvalid'

const message = (key: ErrorKey) => ({ message: key })

/** Largest area the server takes, in any unit. */
export const MAX_AREA = 1_000_000

/** A plain number such as 2, 2.5 or .5: digits with at most one decimal point. */
const NUMBER_PATTERN = /^(\d+\.?\d*|\.\d+)$/

/** The first problem with an area as typed, or undefined when the server will take it. */
export function areaProblem(text: string): ErrorKey | undefined {
  const value = text.trim()
  if (!NUMBER_PATTERN.test(value)) {
    return 'areaRequired'
  }
  if ((value.split('.')[1] ?? '').length > 3) {
    return 'areaDecimals'
  }
  const area = Number(value)
  if (area <= 0) {
    return 'areaAboveZero'
  }
  return area > MAX_AREA ? 'areaTooLarge' : undefined
}

const name = z.string().trim().min(1, message('nameRequired')).max(100, message('nameTooLong'))

export const farmSchema = z.object({
  name,
  // A string, because the drop-down starts empty ('') before a district is chosen
  districtId: z.string().min(1, message('districtRequired')),
  village: z.string().trim().max(100, message('villageTooLong')),
})

export type FarmFormValues = z.input<typeof farmSchema>

export const plotSchema = z.object({
  name,
  areaValue: z.string().superRefine((value, context) => {
    const problem = areaProblem(value)
    if (problem) {
      context.addIssue({ code: 'custom', ...message(problem) })
    }
  }),
  areaUnitCode: z.string().min(1, message('unitRequired')),
})

export type PlotFormValues = z.input<typeof plotSchema>
