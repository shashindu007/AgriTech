// Form rules for sign-up (ATC-001, ATC-007). The same rules as the server, so most mistakes are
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
  | 'ownDistrictRequired'
  | 'businessNameTooLong'
  | 'phoneFormat'
  | 'emailTaken'
  | 'serverInvalid'

const message = (key: ErrorKey) => ({ message: key })

/** BCrypt (on the server) uses only the first 72 bytes, so a longer password is refused. */
const MAX_PASSWORD_BYTES = 72

/** 0, +94 or 0094 and then 9 digits, with spaces or dashes in between (PhoneNumber on the server) */
const PHONE = /^(?:\+94|0094|0)(?:[ -]?\d){9}$/

const bytes = (text: string) => new TextEncoder().encode(text).length

const fullName = z.string().trim().min(2, message('nameRequired')).max(100, message('nameTooLong'))

const accountFields = {
  fullName,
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
}

const buyerFields = {
  businessName: z.string().trim().max(100, message('businessNameTooLong')),
  // A string, because the drop-down starts empty ('') before a district is chosen
  districtId: z.string().min(1, message('ownDistrictRequired')),
  phone: z
    .string()
    .trim()
    .refine((value) => value === '' || PHONE.test(value), message('phoneFormat')),
}

const farmerSchema = z.object({
  ...accountFields,
  districtId: z.string().min(1, message('districtRequired')),
  // Not asked from a farmer; what was typed before choosing "farmer" is not sent
  businessName: z.string(),
  phone: z.string(),
})

/** The rules of each kind of account. All have the same fields, so switching keeps the texts. */
export const registerSchemas = {
  FARMER: farmerSchema,
  BUYER: z.object({ ...accountFields, ...buyerFields }),
}

export type AccountKind = keyof typeof registerSchemas
export type RegisterFormValues = z.input<typeof farmerSchema>

export const buyerProfileSchema = z.object({ fullName, ...buyerFields })
export type BuyerProfileFormValues = z.input<typeof buyerProfileSchema>
