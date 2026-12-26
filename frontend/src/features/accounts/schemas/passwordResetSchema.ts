// Form rules for a forgotten password (ATC-003): the same email and password rules as sign-up.
// Each message is a key in accounts.json (errors.*).
import { z } from 'zod'
import { emailAddress, newPassword, type ErrorKey } from './registerSchema'

export type PasswordResetErrorKey = ErrorKey | 'passwordsDiffer'

export const resetLinkSchema = z.object({ email: emailAddress })

export type ResetLinkValues = z.input<typeof resetLinkSchema>

export const newPasswordSchema = z
  .object({ newPassword, repeatPassword: z.string() })
  .refine(({ newPassword, repeatPassword }) => newPassword === repeatPassword, {
    message: 'passwordsDiffer',
    path: ['repeatPassword'],
  })

export type NewPasswordValues = z.input<typeof newPasswordSchema>
