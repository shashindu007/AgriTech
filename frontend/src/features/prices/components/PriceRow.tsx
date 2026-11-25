import { useTranslation } from 'react-i18next'
import { SproutIcon, Tile } from '../../../components/ui'
import { formatAmount, formatRupees } from '../../../lib/format'
import type { MarketPrice } from '../api/queries'
import styles from './PriceRow.module.css'

const UNIT_CODES = ['ACRE', 'HECTARE', 'PERCH', 'SQ_M', 'KG', 'G', 'TONNE', 'L', 'PIECE'] as const
type UnitCode = (typeof UNIT_CODES)[number]

const isUnitCode = (code: string | undefined): code is UnitCode =>
  UNIT_CODES.includes(code as UnitCode)

/** The server sends null for a price the report does not give. */
const given = (amount: number | null | undefined): amount is number =>
  amount !== null && amount !== undefined

/**
 * One reference price, like the rows of the Home "Reference prices" card: crop on the left,
 * price on the right. Market and price type are written out, never shown by colour alone.
 */
export function PriceRow({ price }: Readonly<{ price: MarketPrice }>) {
  const { t, i18n } = useTranslation('prices')

  // Sinhala name when the screen is in Sinhala and the name exists. Otherwise English, so an
  // untranslated name is never shown as translated (docs/rules/frontend.md).
  const cropName = (i18n.language === 'si' && price.crop?.nameSi) || price.crop?.nameEn
  // Known units get a short label ("/kg"). A unit added later uses the name the server sends,
  // so it shows correctly without a change here.
  const unitCode = price.unit?.code
  const serverUnitName = (i18n.language === 'si' && price.unit?.nameSi) || price.unit?.nameEn
  const unit = isUnitCode(unitCode) ? t(`unit.${unitCode}`) : (serverUnitName ?? unitCode ?? '')

  const { priceMinLkr: min, priceMaxLkr: max, priceAvgLkr: avg } = price
  const range =
    given(min) && given(max) && min !== max
      ? t('row.range', { min: formatRupees(min), max: formatAmount(max) })
      : undefined

  // Main line: the average. Without an average, the range, or else the only price given.
  let mainPrice: string | undefined
  let showRangeBelow = false
  if (given(avg)) {
    mainPrice = formatRupees(avg)
    showRangeBelow = range !== undefined
  } else if (range) {
    mainPrice = range
  } else {
    const only = [min, max].find(given)
    mainPrice = only === undefined ? undefined : formatRupees(only)
  }

  const details = [price.market?.name, price.priceType && t(`priceType.${price.priceType}`)]
    .filter(Boolean)
    .join(' · ')

  return (
    <li>
      <Tile className={styles.row}>
        <span className={styles.icon} aria-hidden="true">
          <SproutIcon />
        </span>
        <div className={styles.crop}>
          <p className={styles.name}>
            {cropName}
            {price.varietyName && <span className={styles.variety}> · {price.varietyName}</span>}
          </p>
          {details && <p className={styles.details}>{details}</p>}
        </div>
        {mainPrice && (
          <div className={styles.price}>
            <p className={styles.amount}>{t('row.perUnit', { price: mainPrice, unit })}</p>
            {showRangeBelow && (
              <p className={styles.range}>
                <span className="visually-hidden">{t('row.rangeLabel')}: </span>
                {range}
              </p>
            )}
          </div>
        )}
      </Tile>
    </li>
  )
}
