// Form rules for farms and plots (ATC-010). The same rules as the server, so most mistakes are
// shown before anything is sent. Each message is a key in farms.json (errors.*).
import { z } from 'zod'
import { coordinateProblem, NUMBER_PATTERN, type CoordinateProblem } from '../../../lib/coordinates'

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
  | 'unitDoesNotFit'
  | 'lengthRequired'
  | 'lengthTooLarge'
  | 'farmNameTaken'
  | 'plotNameTaken'
  | CoordinateProblem
  | 'serverInvalid'

const message = (key: ErrorKey) => ({ message: key })

/** Largest area the server takes, in any unit. */
export const MAX_AREA = 1_000_000

/** Largest length or width the server takes, in metres or feet. */
export const MAX_LENGTH = 10_000

/** The first problem with an area as typed, or undefined when the server will take it. */
export function areaProblem(text: string): ErrorKey | undefined {
  return numberProblem(text, MAX_AREA, {
    required: 'areaRequired',
    aboveZero: 'areaAboveZero',
    tooLarge: 'areaTooLarge',
  })
}

/** The same for a length or a width (ATC-012). */
export function lengthProblem(text: string): ErrorKey | undefined {
  return numberProblem(text, MAX_LENGTH, {
    required: 'lengthRequired',
    aboveZero: 'lengthRequired',
    tooLarge: 'lengthTooLarge',
  })
}

function numberProblem(
  text: string,
  max: number,
  problems: Record<'required' | 'aboveZero' | 'tooLarge', ErrorKey>,
): ErrorKey | undefined {
  const value = text.trim()
  if (!NUMBER_PATTERN.test(value)) {
    return problems.required
  }
  if ((value.split('.')[1] ?? '').length > 3) {
    return 'areaDecimals'
  }
  const number = Number(value)
  if (number <= 0) {
    return problems.aboveZero
  }
  return number > max ? problems.tooLarge : undefined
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
    areaMethod: z.enum(['ENTERED', 'LENGTH_WIDTH']),
    areaValue: z.string(),
    length: z.string(),
    width: z.string(),
    lengthUnit: z.enum(['METRE', 'FOOT']),
    areaUnitCode: z.string().min(1, message('unitRequired')),
    latitude: z.string(),
    longitude: z.string(),
    // '' when the farmer is not sure (ATC-014); the lists only offer the server's choices
    soilType: z.string(),
    irrigation: z.string(),
    waterSource: z.string(),
  })
  .superRefine(({ areaMethod, areaValue, length, width, latitude, longitude }, context) => {
    const problems = {
      // Only the fields that are on the screen for this method
      ...(areaMethod === 'ENTERED'
        ? { areaValue: areaProblem(areaValue) }
        : { length: lengthProblem(length), width: lengthProblem(width) }),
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
