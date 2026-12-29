// Form rules for the shop of a dealer (ATC-077). The same rules as the server, so most mistakes are
// shown before anything is sent. Each message is a key in inputshop.json (errors.*).
import { z } from 'zod'
import { coordinateProblem, type CoordinateProblem } from '../../../lib/coordinates'
import { isPhoneNumber } from '../../../lib/phone'

export type ShopErrorKey =
  | 'descriptionTooLong'
  | 'addressRequired'
  | 'addressTooLong'
  | 'phoneFormat'
  | 'openingHoursTooLong'
  | CoordinateProblem
  | 'serverInvalid'

const message = (key: ShopErrorKey) => ({ message: key })

export const MAX_DESCRIPTION = 1000

export const shopSchema = z
  .object({
    description: z.string().trim().max(MAX_DESCRIPTION, message('descriptionTooLong')),
    address: z
      .string()
      .trim()
      .min(1, message('addressRequired'))
      .max(200, message('addressTooLong')),
    phone: z.string().trim().refine(isPhoneNumber, message('phoneFormat')),
    openingHours: z.string().trim().max(200, message('openingHoursTooLong')),
    latitude: z.string(),
    longitude: z.string(),
  })
  .superRefine(({ latitude, longitude }, context) => {
    const problems = {
      latitude: coordinateProblem('latitude', latitude, longitude),
      longitude: coordinateProblem('longitude', longitude, latitude),
    }
    for (const [field, problem] of Object.entries(problems)) {
      if (problem) context.addIssue({ code: 'custom', path: [field], ...message(problem) })
    }
  })

export type ShopFormValues = z.input<typeof shopSchema>
