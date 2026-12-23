// Form rules for farmer sign-up (ATC-001). The same rules as the server, so most mistakes are
// shown before anything is sent. Each message is a key in accounts.json (errors.*).
import { z } from 'zod'

export type ErrorKey =
  | 'nameRequired'
  | 'nameTooLong'
  | 'emailRequired'
  | 'emailFormat'
  | 'emailTooLong'
  | 'passwordLength'
  | 'passwordMix'
  | 'districtRequired'
  | 'emailTaken'
  | 'serverInvalid'

const message = (key: ErrorKey) => ({ message: key })

/** BCrypt (on the server) uses only the first 72 bytes, so a longer password is refused. */
const MAX_PASSWORD_BYTES = 72

const bytes = (text: string) => new TextEncoder().encode(text).length

export const registerSchema = z.object({
  fullName: z.string().trim().min(2, message('nameRequired')).max(100, message('nameTooLong')),
  email: z
    .string()
    .trim()
    .min(1, message('emailRequired'))
    .max(254, message('emailTooLong'))
    .pipe(z.email(message('emailFormat'))),
  // Not trimmed: a space can be part of a password
  password: z
    .string()
    .min(8, message('passwordLength'))
    .refine((value) => bytes(value) <= MAX_PASSWORD_BYTES, message('passwordLength'))
    .refine((value) => /\p{L}/u.test(value) && /\d/.test(value), message('passwordMix')),
  // A string, because the drop-down starts empty ('') before a district is chosen
  districtId: z.string().min(1, message('districtRequired')),
})

export type RegisterFormValues = z.input<typeof registerSchema>
