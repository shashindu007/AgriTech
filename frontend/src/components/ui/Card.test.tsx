import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Card, Tile } from './Card'

describe('Card', () => {
  it('shows a title heading, an action and the content', () => {
    render(
      <Card title="Reference prices" action={<a href="/prices">All prices</a>}>
        <Tile>Beans Rs 380 /kg</Tile>
      </Card>,
    )

    expect(screen.getByRole('heading', { name: 'Reference prices' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All prices' })).toBeInTheDocument()
    expect(screen.getByText('Beans Rs 380 /kg')).toBeInTheDocument()
  })

  it('has no header when there is no title or action', () => {
    render(<Card tone="tint">2 new offers on your beans</Card>)

    expect(screen.queryByRole('heading')).not.toBeInTheDocument()
    expect(screen.getByText('2 new offers on your beans')).toHaveAttribute('data-tone', 'tint')
  })
})
