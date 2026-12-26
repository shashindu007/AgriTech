// Form rules for the farmer's own profile (ATC-004): the same rules as the server. Each message is
// a key in accounts.json (errors.*).
import { z } from 'zod'
import { fullName, phone, type ErrorKey } from './registerSchema'

export type FarmerErrorKey = ErrorKey | 'villageTooLong' | 'yearInvalid' | 'aboutTooLong'

const message = (key: FarmerErrorKey) => ({ message: key })

/** The first year the server takes; the last one is this year */
const FIRST_YEAR = 1940

/** @param thisYear the year now in Sri Lanka, from the caller so tests can choose it */
export function farmerProfileSchema(thisYear: number) {
  return z.object({
    fullName,
    // A string, because the drop-down starts empty ('') before one is chosen
    districtId: z.string().min(1, message('districtRequired')),
    village: z.string().trim().max(100, message('villageTooLong')),
    phone,
    farmingSince: z
      .string()
      .trim()
      .refine(
        (value) =>
          value === '' ||
          (/^\d{4}$/.test(value) && Number(value) >= FIRST_YEAR && Number(value) <= thisYear),
        message('yearInvalid'),
      ),
    about: z.string().trim().max(500, message('aboutTooLong')),
  })
}

export type FarmerProfileValues = z.input<ReturnType<typeof farmerProfileSchema>>
