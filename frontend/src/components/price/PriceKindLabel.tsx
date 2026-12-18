import { useTranslation } from 'react-i18next'
import { Badge } from '../ui'

/**
 * The three kinds of price on the website (ATC-053). Users must never mix them up:
 * - reference: from a market report (prices page). Never a real sale price.
 * - asking: what the farmer asks on a listing (marketplace, ATC-055).
 * - offer: what a buyer offers on a listing (marketplace, ATC-063).
 */
export type PriceKind = 'reference' | 'asking' | 'offer'

/**
 * Says which kind of price is shown, in words (never by colour alone). Every screen uses this
 * label, so the same kind of price always has the same name. Usage note: README.md.
 */
export function PriceKindLabel({ kind }: Readonly<{ kind: PriceKind }>) {
  const { t } = useTranslation()
  return <Badge tone="neutral">{t(`priceKind.${kind}`)}</Badge>
}
