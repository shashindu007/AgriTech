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
  | 'latitudeRange'
  | 'longitudeRange'
  | 'locationIncomplete'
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

/** A box around Sri Lanka and its islands, the same as on the server (SaveLocation). */
const SRI_LANKA = {
  latitude: { min: 5.8, max: 9.95, problem: 'latitudeRange' },
  longitude: { min: 79.4, max: 82, problem: 'longitudeRange' },
} as const

/**
 * The problem with one coordinate as typed. No place at all is fine, but one coordinate needs the
 * other one too.
 */
export function coordinateProblem(
  which: keyof typeof SRI_LANKA,
  text: string,
  other: string,
): ErrorKey | undefined {
  const value = text.trim()
  if (value === '') {
    return other.trim() === '' ? undefined : 'locationIncomplete'
  }
  const { min, max, problem } = SRI_LANKA[which]
  return NUMBER_PATTERN.test(value) && Number(value) >= min && Number(value) <= max
    ? undefined
    : problem
}

const name = z.string().trim().min(1, message('nameRequired')).max(100, message('nameTooLong'))

export const farmSchema = z.object({
  name,
  // A string, because the drop-down starts empty ('') before a district is chosen
  districtId: z.string().min(1, message('districtRequired')),
  village: z.string().trim().max(100, message('villageTooLong')),
})

export type FarmFormValues = z.input<typeof farmSchema>

export const plotSchema = z
  .object({
    name,
    areaValue: z.string().superRefine((value, context) => {
      const problem = areaProblem(value)
      if (problem) {
        context.addIssue({ code: 'custom', ...message(problem) })
      }
    }),
    areaUnitCode: z.string().min(1, message('unitRequired')),
    latitude: z.string(),
    longitude: z.string(),
  })
  .superRefine(({ latitude, longitude }, context) => {
    const problems = {
      latitude: coordinateProblem('latitude', latitude, longitude),
      longitude: coordinateProblem('longitude', longitude, latitude),
    }
    for (const [field, problem] of Object.entries(problems)) {
      if (problem) {
        context.addIssue({ code: 'custom', path: [field], ...message(problem) })
      }
    }
  })

export type PlotFormValues = z.input<typeof plotSchema>
