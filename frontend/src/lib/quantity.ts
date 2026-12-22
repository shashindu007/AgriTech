// Quantities of produce, water and inputs. The database type is numeric(12,3).

/** 9 digits before the point and at most 3 after it */
const QUANTITY = /^\d{1,9}(\.\d{1,3})?$/

/** "" (left empty) or a quantity above 0 with at most 3 decimals. The server checks the same. */
export function isQuantity(value: string): boolean {
  return value === '' || (QUANTITY.test(value) && Number(value) > 0)
}

/** 1250.5 -> "1,250.5", the same in every language */
export const formatQuantity = (value: number) =>
  value.toLocaleString('en-LK', { maximumFractionDigits: 3 })
