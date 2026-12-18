import { useTranslation } from 'react-i18next'
import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { Table, type TableColumn } from '../../../components/ui'
import { formatAmount, formatReportDate, formatRupees } from '../../../lib/format'
import type { PriceTrendPoint, PriceTrendSeries } from '../api/trendQueries'
import styles from './PriceTrendCard.module.css'
import { formatAxisDate, pricedPoints, toChartPoints, type ChartPoint } from './trendChartData'

type PriceTrendChartProps = {
  series: PriceTrendSeries
  /** The unit after "Rs", for example "kg" */
  unit: string
  /** What the chart shows, in words: read by screen readers instead of the picture */
  summary: string
}

/**
 * The price trend chart (ATC-049): the average price of each report, on a real time line.
 * Only reported prices are drawn: the line is straight between two reports (never a smooth
 * curve, which would show prices nobody reported) and stops where reports are missing.
 * Loaded only when a chart is shown, so the price list does not wait for the chart library.
 */
export default function PriceTrendChart({ series, unit, summary }: Readonly<PriceTrendChartProps>) {
  const { t } = useTranslation('prices')
  const data = toChartPoints(series.points ?? [])
  const first = data[0]?.time ?? 0
  const last = data.at(-1)?.time ?? 0
  const manyYears = new Date(first).getFullYear() !== new Date(last).getFullYear()

  const columns: TableColumn<PriceTrendPoint>[] = [
    { header: t('trend.table.date'), cell: (point) => formatReportDate(point.reportDate ?? '') },
    {
      header: t('trend.table.average', { unit }),
      cell: (point) => (point.priceAvgLkr == null ? '–' : formatRupees(point.priceAvgLkr)),
      align: 'end',
    },
    {
      header: t('trend.table.range'),
      cell: (point) =>
        point.priceMinLkr == null || point.priceMaxLkr == null
          ? '–'
          : t('row.range', {
              min: formatRupees(point.priceMinLkr),
              max: formatRupees(point.priceMaxLkr),
            }),
      align: 'end',
    },
  ]

  return (
    <>
      {/* The picture is hidden from screen readers; they get the summary and the table */}
      <div className={styles.chart} role="img" aria-label={summary}>
        <ResponsiveContainer
          width="100%"
          height={240}
          initialDimension={{ width: 320, height: 240 }}
        >
          <LineChart data={data} margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
            <CartesianGrid vertical={false} />
            <XAxis
              dataKey="time"
              type="number"
              scale="time"
              domain={['dataMin', 'dataMax']}
              tickFormatter={(time: number) => formatAxisDate(time, manyYears)}
              minTickGap={24}
            />
            <YAxis
              width="auto"
              tickFormatter={(price: number) => formatAmount(price)}
              domain={['auto', 'auto']}
            />
            <Tooltip
              content={({ active, payload }) => (
                <TrendTooltip active={active} payload={payload} unit={unit} />
              )}
            />
            <Line
              type="linear"
              dataKey="avg"
              connectNulls={false}
              isAnimationActive={false}
              dot={{ r: 3 }}
              activeDot={{ r: 5 }}
            />
          </LineChart>
        </ResponsiveContainer>
      </div>
      <details className={styles.tableToggle}>
        <summary>{t('trend.showTable')}</summary>
        <Table
          caption={summary}
          columns={columns}
          rows={[...(series.points ?? [])].reverse()}
          rowKey={(point) => point.reportDate ?? ''}
        />
      </details>
      <p className={styles.note}>{t('trend.note', { count: pricedPoints(series).length })}</p>
    </>
  )
}

type TrendTooltipProps = {
  active?: boolean
  /** What Recharts gives the tooltip: the chart point is in payload[0].payload */
  payload?: ReadonlyArray<{ payload?: unknown }>
  unit: string
}

/**
 * The report under the finger or mouse: date, average and range. Breaks show nothing.
 * Exported for tests: jsdom cannot hover the chart, so the tooltip is tested on its own.
 */
export function TrendTooltip({ active, payload, unit }: TrendTooltipProps) {
  const { t } = useTranslation('prices')
  const point = payload?.[0]?.payload as ChartPoint | undefined
  if (!active || !point || point.isBreak) {
    return null
  }
  return (
    <div className={styles.tooltip}>
      <p className={styles.tooltipDate}>{formatReportDate(point.reportDate)}</p>
      {point.avg !== null && <p>{t('row.perUnit', { price: formatRupees(point.avg), unit })}</p>}
      {point.min !== null && point.max !== null && (
        <p className={styles.tooltipRange}>
          {t('row.rangeLabel')}:{' '}
          {t('row.range', { min: formatRupees(point.min), max: formatRupees(point.max) })}
        </p>
      )}
    </div>
  )
}
