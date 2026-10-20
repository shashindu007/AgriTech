import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ProgressBar } from './ProgressBar'

describe('ProgressBar', () => {
  it('tells screen readers the value', () => {
    render(<ProgressBar value={38} max={70} label="Days to harvest" />)

    const bar = screen.getByRole('progressbar', { name: 'Days to harvest' })
    expect(bar).toHaveAttribute('aria-valuenow', '38')
    expect(bar).toHaveAttribute('aria-valuemax', '70')
  })

  it('never goes below 0 or above the maximum', () => {
    render(
      <>
        <ProgressBar value={90} max={75} label="Too high" tone="harvest" />
        <ProgressBar value={-5} max={10} label="Too low" />
      </>,
    )

    expect(screen.getByRole('progressbar', { name: 'Too high' })).toHaveAttribute(
      'aria-valuenow',
      '75',
    )
    expect(screen.getByRole('progressbar', { name: 'Too low' })).toHaveAttribute(
      'aria-valuenow',
      '0',
    )
  })

  it('does not break when the maximum is 0', () => {
    render(<ProgressBar value={3} max={0} label="No plan yet" />)

    expect(screen.getByRole('progressbar', { name: 'No plan yet' })).toHaveAttribute(
      'aria-valuemax',
      '1',
    )
  })
})
