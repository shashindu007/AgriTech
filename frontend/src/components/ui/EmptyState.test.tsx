import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Button } from './Button'
import { EmptyState } from './EmptyState'

describe('EmptyState', () => {
  it('shows the title, the help text and the next step', () => {
    render(
      <EmptyState
        title="No plots yet"
        text="Add your first plot to start your farm records."
        action={<Button>Add a plot</Button>}
      />,
    )

    expect(screen.getByText('No plots yet')).toBeInTheDocument()
    expect(screen.getByText('Add your first plot to start your farm records.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add a plot' })).toBeInTheDocument()
  })

  it('works with only a title', () => {
    render(<EmptyState title="No offers yet" />)

    expect(screen.getByText('No offers yet')).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
