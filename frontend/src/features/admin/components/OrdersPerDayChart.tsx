import { useTranslation } from 'react-i18next'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { Table } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { formatQuantity } from '../../../lib/quantity'
import type { DayCount } from '../api/statisticsQueries'
import styles from './Statistics.module.css'

type OrdersPerDayChartProps = {
  /** Every day of the period, also with 0, the oldest first */
  perDay: DayCount[]
  /** What the chart shows, in words: read by screen readers instead of the picture */
  summary: string
}

/**
 * The new orders of each day as bars (ATC-096). The same numbers are in the table under it. Loaded
 * only when it is shown, so the page does not wait for the chart library.
 */
export default function OrdersPerDayChart({ perDay, summary }: Readonly<OrdersPerDayChartProps>) {
  const { t } = useTranslation('admin')

  return (
    <>
      <div className={styles.chart} role="img" aria-label={summary}>
        <ResponsiveContainer
          width="100%"
          height={220}
          initialDimension={{ width: 320, height: 220 }}
        >
          <BarChart data={perDay} margin={{ top: 8, right: 0, bottom: 0, left: 0 }}>
            <CartesianGrid vertical={false} />
            <XAxis
              dataKey="day"
              tickFormatter={(day: string) => formatReportDate(day).replace(/^\w+ /, '')}
              tickLine={false}
              minTickGap={24}
            />
            <YAxis width="auto" allowDecimals={false} axisLine={false} tickLine={false} />
            <Tooltip
              content={({ active, payload }) => <DayTooltip active={active} payload={payload} />}
            />
            <Bar dataKey="orders" maxBarSize={24} radius={[4, 4, 0, 0]} isAnimationActive={false} />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <p className={styles.quiet}>{t('statistics.todayNote')}</p>
      <details className={styles.table}>
        <summary>{t('statistics.showTable')}</summary>
        <Table
          caption={summary}
          columns={[
            { header: t('statistics.day'), cell: ({ day }) => formatReportDate(day ?? '') },
            {
              header: t('statistics.newOrders'),
              cell: ({ orders }) => formatQuantity(orders ?? 0),
              align: 'end',
            },
          ]}
          rows={[...perDay].reverse()}
          rowKey={({ day }) => day ?? ''}
        />
      </details>
    </>
  )
}

type DayTooltipProps = {
  active?: boolean
  /** What Recharts gives the tooltip: the day is in payload[0].payload */
  payload?: ReadonlyArray<{ payload?: unknown }>
}

/**
 * The day under the finger or mouse. Exported for tests: jsdom cannot hover the chart, so the
 * tooltip is tested on its own.
 */
export function DayTooltip({ active, payload }: Readonly<DayTooltipProps>) {
  const { t } = useTranslation('admin')
  const day = payload?.[0]?.payload as DayCount | undefined
  if (!active || !day) return null
  return (
    <div className={styles.tooltip}>
      <p className={styles.tooltipDay}>{formatReportDate(day.day ?? '')}</p>
      <p>{t('statistics.ordersCount', { count: day.orders ?? 0 })}</p>
    </div>
  )
}
