/** 0, +94 or 0094 and then 9 digits, with spaces or dashes in between (PhoneNumber on the server) */
const SRI_LANKAN = /^(?:\+94|0094|0)(?:[ -]?\d){9}$/

/** Whether the server takes this phone number. */
export function isPhoneNumber(text: string): boolean {
  return SRI_LANKAN.test(text.trim())
}

/** A saved number as people write it here: "+94771234567" -> "077 123 4567". */
export function formatPhone(saved: string): string {
  const [, area, start, end] = /^\+94(\d{2})(\d{3})(\d{4})$/.exec(saved) ?? []
  return area ? `0${area} ${start} ${end}` : saved
}
