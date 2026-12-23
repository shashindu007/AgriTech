// Rupee amounts typed in a form. The database type is numeric(12,2).

/** The largest amount that fits the database: 10 digits before the point */
export const MAX_MONEY = 9_999_999_999.99

const MONEY = /^\d+(\.\d{1,2})?$/

/** "" (left empty) or rupees above 0 with at most 2 decimals (cents). The server checks the same. */
export function isMoney(value: string): boolean {
  return value === '' || (MONEY.test(value) && Number(value) > 0 && Number(value) <= MAX_MONEY)
}

/**
 * Price × quantity, rounded to cents like the server. It counts in cents and thousandths, because
 * 1.15 × 100 is not exactly 115 in JavaScript.
 */
export function totalOf(price: number, quantity: number): number {
  return Math.round((Math.round(price * 100) * Math.round(quantity * 1000)) / 1000) / 100
}
