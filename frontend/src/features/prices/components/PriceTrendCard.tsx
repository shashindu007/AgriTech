import { lazy, Suspense, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, Select } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import { isNoAccess } from '../../../lib/queryProblems'
import { usePriceFilterOptions, type PriceFilters } from '../api/queries'
import { trendChoice, usePriceTrend, type PriceTrendSeries } from '../api/trendQueries'
import styles from './PriceTrendCard.module.css'
import { pricedPoints } from './trendChartData'

// The chart library is big, so it is loaded only when a chart is really shown
const PriceTrendChart = lazy(() => import('./PriceTrendChart'))

type PriceTrendCardProps = {
  filters: PriceFilters
  /** The page already explains wrong dates, so the card stays away then */
  datesBackwards: boolean
}

/**
 * Price trend (ATC-049) for the crop, market and price type chosen in the filters. The chart
 * appears only when the server says there is enough verified history; otherwise the card
 * says how many reports there are and how many are needed.
 */
export function PriceTrendCard({ filters, datesBackwards }: Readonly<PriceTrendCardProps>) {
  const { t } = useTranslation('prices')
  const choice = trendChoice(filters)
  const trend = usePriceTrend(choice, !datesBackwards)
  // The crop and market names come from the filter lists. Waiting for them too means the
  // heading never shows a trend without saying whose prices they are.
  const options = usePriceFilterOptions()

  if (datesBackwards) {
    return null
  }

  return (
    <Card title={t('trend.title')} aria-label={t('trend.title')}>
      <OldDataNotice queries={[trend]} />
      {choice === undefined ? (
        <p className={styles.text}>{t('trend.chooseAll')}</p>
      ) : trend.isPending || options.isPending ? (
        <p className={styles.text} role="status">
          {t('trend.loading')}
        </p>
      ) : !trend.data || isNoAccess(trend.error) ? (
        <div className={styles.error}>
          <Alert tone="error" title={t('trend.errorTitle')}>
            {t('state.errorText')}
          </Alert>
          <Button variant="secondary" onClick={() => void trend.refetch()}>
            {t('state.retry')}
          </Button>
        </div>
      ) : (trend.data.series ?? []).length === 0 ? (
        <p className={styles.text}>{t('trend.noPrices')}</p>
      ) : (
        // A new choice starts again at its fullest line
        <TrendLines
          key={JSON.stringify(choice)}
          series={trend.data.series ?? []}
          minimumPoints={trend.data.minimumPoints ?? 3}
          filters={filters}
          from={trend.data.from}
          to={trend.data.to}
        />
      )}
    </Card>
  )
}

type TrendLinesProps = {
  series: PriceTrendSeries[]
  minimumPoints: number
  filters: PriceFilters
  from?: string
  to?: string
}

/** One line at a time. With several (varieties, units or sources) a list picks the line. */
function TrendLines({ series, minimumPoints, filters, from, to }: Readonly<TrendLinesProps>) {
  const { t, i18n } = useTranslation('prices')
  const options = usePriceFilterOptions()
  const [index, setIndex] = useState(0)
  const line = series[Math.min(index, series.length - 1)]

  const language = i18n.language
  const crop = options.data?.crops?.find((item) => item.id === filters.cropId)
  const cropName = (language === 'si' && crop?.nameSi) || crop?.nameEn || ''
  const marketName = options.data?.markets?.find((item) => item.id === filters.marketId)?.name ?? ''
  const priceType = filters.priceType ? t(`priceType.${filters.priceType}`) : ''
  const unitName = (item: PriceTrendSeries) => {
    const code = item.unit?.code ?? ''
    return t(`unit.${code}`, { defaultValue: item.unit?.nameEn ?? code })
  }
  const unit = unitName(line)
  const priced = pricedPoints(line)

  // The server makes one line per variety, unit and source. The unit is named only when the
  // lines use more than one, so "Green · HARTI · kg" and "Green · HARTI · bag" never read alike.
  const severalUnits = new Set(series.map((item) => item.unit?.code ?? '')).size > 1

  // "Green · HARTI", or only the source when the report gives no variety. A source the website
  // has no text for shows the name the server sends (as in PriceDateGroup).
  const lineName = (item: PriceTrendSeries) => {
    const code = item.source?.code
    const source =
      code === 'HARTI' || code === 'ADMIN_MANUAL' ? t(`source.${code}`) : (item.source?.name ?? '')
    return [item.varietyName, source, severalUnits ? unitName(item) : '']
      .filter(Boolean)
      .join(' · ')
  }
  // Variety, unit and source together are unique, so the key never repeats
  const lineKey = (item: PriceTrendSeries) =>
    [item.varietyName ?? '', item.unit?.code ?? '', item.source?.code ?? ''].join('|')

  // Only the names that are known, so a missing name never leaves an empty "·"
  const what = [cropName, marketName, priceType].filter(Boolean).join(' · ')
  const heading = t('trend.heading', { what, unit })

  return (
    <div className={styles.body}>
      <p className={styles.heading}>{heading}</p>
      {series.length > 1 && (
        <Select
          label={t('trend.line')}
          value={index}
          onChange={(event) => setIndex(Number(event.target.value))}
        >
          {series.map((item, position) => (
            <option key={lineKey(item)} value={position}>
              {lineName(item)}
            </option>
          ))}
        </Select>
      )}
      <p className={styles.meta}>
        {series.length === 1 && `${lineName(line)} · `}
        {from && to && t('trend.dates', { from: formatReportDate(from), to: formatReportDate(to) })}
      </p>
      {line.enoughHistory ? (
        <Suspense
          fallback={
            <p className={styles.text} role="status">
              {t('trend.loading')}
            </p>
          }
        >
          <PriceTrendChart
            series={line}
            unit={unit}
            summary={t('trend.summary', {
              heading,
              count: priced.length,
              first: formatRupees(priced[0]?.priceAvgLkr ?? 0),
              firstDate: formatReportDate(priced[0]?.reportDate ?? ''),
              last: formatRupees(priced.at(-1)?.priceAvgLkr ?? 0),
              lastDate: formatReportDate(priced.at(-1)?.reportDate ?? ''),
            })}
          />
        </Suspense>
      ) : (
        <p className={styles.text}>
          {t('trend.notEnough', { count: priced.length, minimum: minimumPoints })}
        </p>
      )}
    </div>
  )
}
