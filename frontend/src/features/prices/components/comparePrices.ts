// Compares reference prices with the target of a price alert, the way the server does (ATC-052,
// PriceTarget and AlertDirection). It only helps in the form: the server decides who gets a message.
import type { AlertDirection } from '../api/alertQueries'
import type { MarketPrice } from '../api/queries'

/** A reported price, and the amount of it that counts for a target */
export type ComparedPrice = { price: MarketPrice; amount: number }

/** The average. Without it, the lowest price for "or more" and the highest for "or less". */
function comparedAmount(price: MarketPrice, direction: AlertDirection): number | undefined {
  const withoutAverage = direction === 'AT_OR_ABOVE' ? price.priceMinLkr : price.priceMaxLkr
  return price.priceAvgLkr ?? withoutAverage ?? undefined
}

export function reaches(amount: number, direction: AlertDirection, target: number): boolean {
  return direction === 'AT_OR_ABOVE' ? amount >= target : amount <= target
}

/**
 * The price of the newest report in this unit. With several on that day (other markets or
 * varieties), the best one for the target. The server sends the newest report first.
 */
export function latestPrice(
  prices: readonly MarketPrice[],
  unitCode: string | undefined,
  direction: AlertDirection,
): ComparedPrice | undefined {
  const inUnit = prices.flatMap((price) => {
    const amount = price.unit?.code === unitCode ? comparedAmount(price, direction) : undefined
    return amount === undefined ? [] : [{ price, amount }]
  })
  return inUnit
    .filter(({ price }) => price.reportDate === inUnit[0].price.reportDate)
    .sort((a, b) => (direction === 'AT_OR_ABOVE' ? b.amount - a.amount : a.amount - b.amount))[0]
}
