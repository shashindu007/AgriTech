import type { Listing } from '../api/queries'

/**
 * What is already sold of a listing (ATC-061). Rounded to the 3 decimals of the database, because
 * 0.3 - 0.1 is not exactly 0.2 in JavaScript.
 */
export function soldQuantity({ quantityTotal = 0, quantityAvailable = quantityTotal }: Listing) {
  return Number((quantityTotal - quantityAvailable).toFixed(3))
}
