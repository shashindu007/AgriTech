import { render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { TrendTooltip } from '../components/PriceTrendChart'
import type { ChartPoint } from '../components/trendChartData'

// Made-up prices only (docs/rules/README.md: never invent real prices)
function point(extra: Partial<ChartPoint> = {}): ChartPoint {
  return {
    time: 0,
    reportDate: '2026-11-08',
    avg: 340,
    min: 320,
    max: 360,
    isBreak: false,
    ...extra,
  }
}

function renderTooltip(active: boolean, chartPoint?: ChartPoint) {
  return render(
    <TrendTooltip
      active={active}
      payload={chartPoint ? [{ payload: chartPoint }] : []}
      unit="kg"
    />,
  )
}

beforeEach(() => {
  // Dates show the year when it is not this year, so "today" is fixed
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-11-20T06:00:00Z') })
})

afterEach(() => {
  vi.useRealTimers()
})

describe('Price trend tooltip', () => {
  it('shows the date, the average and the range of the report', () => {
    renderTooltip(true, point())

    expect(screen.getByText('Sun 8 Nov')).toBeInTheDocument()
    expect(screen.getByText('Rs 340 /kg')).toBeInTheDocument()
    expect(screen.getByText(/Lowest to highest/)).toHaveTextContent('Rs 320 – Rs 360')
  })

  it('leaves out the average or the range when the report has none', () => {
    renderTooltip(true, point({ avg: null, max: null }))

    expect(screen.getByText('Sun 8 Nov')).toBeInTheDocument()
    expect(screen.queryByText(/\/kg/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Lowest to highest/)).not.toBeInTheDocument()
  })

  it('shows nothing on a break in the line, so no price is made up', () => {
    const { container } = renderTooltip(true, point({ isBreak: true, reportDate: '', avg: null }))

    expect(container).toBeEmptyDOMElement()
  })

  it('shows nothing when no report is under the finger or mouse', () => {
    expect(renderTooltip(false, point()).container).toBeEmptyDOMElement()
    expect(renderTooltip(true).container).toBeEmptyDOMElement()
  })
})
