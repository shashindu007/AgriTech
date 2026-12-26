// Form rules for sign-up (ATC-001, ATC-007, ATC-008). The same rules as the server, so most mistakes are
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
  | 'businessDistrictRequired'
  | 'workDistrictRequired'
  | 'businessNameRequired'
  | 'businessNameTooLong'
  | 'registrationNumberRequired'
  | 'officerNumberRequired'
  | 'numberTooLong'
  | 'serviceAreaTooLong'
  | 'phoneFormat'
  | 'emailTaken'
  | 'serverInvalid'

const message = (key: ErrorKey) => ({ message: key })

/** BCrypt (on the server) uses only the first 72 bytes, so a longer password is refused. */
const MAX_PASSWORD_BYTES = 72

/** 0, +94 or 0094 and then 9 digits, with spaces or dashes in between (PhoneNumber on the server) */
const PHONE = /^(?:\+94|0094|0)(?:[ -]?\d){9}$/

const bytes = (text: string) => new TextEncoder().encode(text).length

export const fullName = z
  .string()
  .trim()
  .min(2, message('nameRequired'))
  .max(100, message('nameTooLong'))

/** The rules of a new password, also for a password reset (ATC-003) */
export const newPassword = z
  // Not trimmed: a space can be part of a password
  .string()
  .min(8, message('passwordLength'))
  .refine((value) => bytes(value) <= MAX_PASSWORD_BYTES, message('passwordLength'))
  .refine((value) => /\p{L}/u.test(value) && /\d/.test(value), message('passwordMix'))

/** The rules of an email address, also for asking for a reset link (ATC-003) */
export const emailAddress = z
  .string()
  .trim()
  .min(1, message('emailRequired'))
  .max(254, message('emailTooLong'))
  .pipe(z.email(message('emailFormat')))

const accountFields = {
  fullName,
  email: emailAddress,
  password: newPassword,
}

export const phone = z
  .string()
  .trim()
  .refine((value) => value === '' || PHONE.test(value), message('phoneFormat'))

const required = (max: number, missing: ErrorKey, tooLong: ErrorKey) =>
  z.string().trim().min(1, message(missing)).max(max, message(tooLong))

/** Every field that some kind of account has. The ones of another kind are not checked or sent. */
const unusedFields = {
  businessName: z.string(),
  registrationNumber: z.string(),
  officerNumber: z.string(),
  serviceArea: z.string(),
  phone: z.string(),
}

// A district is a string, because the drop-down starts empty ('') before one is chosen
const profileFields = {
  FARMER: {
    ...unusedFields,
    districtId: z.string().min(1, message('districtRequired')),
  },
  BUYER: {
    ...unusedFields,
    businessName: z.string().trim().max(100, message('businessNameTooLong')),
    districtId: z.string().min(1, message('ownDistrictRequired')),
    phone,
  },
  DEALER: {
    ...unusedFields,
    businessName: required(100, 'businessNameRequired', 'businessNameTooLong'),
    registrationNumber: required(50, 'registrationNumberRequired', 'numberTooLong'),
    districtId: z.string().min(1, message('businessDistrictRequired')),
    phone,
  },
  OFFICER: {
    ...unusedFields,
    officerNumber: required(50, 'officerNumberRequired', 'numberTooLong'),
    districtId: z.string().min(1, message('workDistrictRequired')),
    serviceArea: z.string().trim().max(100, message('serviceAreaTooLong')),
    phone,
  },
}

export type AccountKind = keyof typeof profileFields

/** The rules of each kind of account. All have the same fields, so switching keeps the texts. */
export const registerSchemas = {
  FARMER: z.object({ ...accountFields, ...profileFields.FARMER }),
  BUYER: z.object({ ...accountFields, ...profileFields.BUYER }),
  DEALER: z.object({ ...accountFields, ...profileFields.DEALER }),
  OFFICER: z.object({ ...accountFields, ...profileFields.OFFICER }),
}

export type RegisterFormValues = z.input<typeof registerSchemas.FARMER>

/** Changing the details of an account that exists: the same rules without email and password */
export const profileSchemas = {
  BUYER: z.object({ fullName, ...profileFields.BUYER }),
  DEALER: z.object({ fullName, ...profileFields.DEALER }),
  OFFICER: z.object({ fullName, ...profileFields.OFFICER }),
}

export type ProfileFormValues = z.input<typeof profileSchemas.BUYER>
export type ProfileFieldName = Exclude<keyof ProfileFormValues, 'fullName'>

export const EMPTY_PROFILE: Record<ProfileFieldName, string> = {
  businessName: '',
  registrationNumber: '',
  officerNumber: '',
  serviceArea: '',
  districtId: '',
  phone: '',
}
