import { describe, expect, it } from 'vitest'
import { formatPhone, isPhoneNumber } from './phone'

describe('Sri Lankan phone numbers', () => {
  it.each(['0771234567', '077 123 4567', '+94 77-123-4567', '0094771234567', ' 0112345678 '])(
    'takes %s',
    (text) => expect(isPhoneNumber(text)).toBe(true),
  )

  it.each(['', '12345', '771234567', '07712345678', 'my phone'])('refuses %j', (text) =>
    expect(isPhoneNumber(text)).toBe(false),
  )

  it('writes a saved number the way people do here', () => {
    expect(formatPhone('+94771234567')).toBe('077 123 4567')
    expect(formatPhone('unknown')).toBe('unknown')
  })
})
