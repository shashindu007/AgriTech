// Form rules for sign-in (ATC-002). The sign-up password rules are not repeated here: a password
// that breaks them is simply wrong. Each message is a key in accounts.json (errors.*).
import { z } from 'zod'

export type SignInErrorKey = 'emailRequired' | 'emailFormat' | 'passwordRequired'

const message = (key: SignInErrorKey) => ({ message: key })

export const signInSchema = z.object({
  email: z
    .string()
    .trim()
    .min(1, message('emailRequired'))
    .pipe(z.email(message('emailFormat'))),
  // Not trimmed: a space can be part of a password
  password: z.string().min(1, message('passwordRequired')),
})

export type SignInValues = z.input<typeof signInSchema>
