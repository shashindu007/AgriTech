import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Badge } from './Badge'

describe('Badge', () => {
  it('shows its text with the chosen tone', () => {
    render(<Badge tone="green">Flowering</Badge>)

    expect(screen.getByText('Flowering')).toHaveAttribute('data-tone', 'green')
  })

  it('adds a dot only for "ready to harvest"', () => {
    const { container } = render(
      <>
        <Badge tone="ready">Ready to harvest</Badge>
        <Badge>Planned</Badge>
      </>,
    )

    expect(container.querySelectorAll('[aria-hidden="true"]')).toHaveLength(1)
    expect(screen.getByText('Planned')).toHaveAttribute('data-tone', 'neutral')
  })
})
