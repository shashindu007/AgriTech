import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Chip } from './Chip'

describe('Chip', () => {
  it('tells screen readers if it is selected', () => {
    render(
      <>
        <Chip selected>All · 3</Chip>
        <Chip>Flowering</Chip>
      </>,
    )

    expect(screen.getByRole('button', { name: 'All · 3' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Flowering' })).toHaveAttribute(
      'aria-pressed',
      'false',
    )
  })

  it('calls onClick when tapped', async () => {
    const onClick = vi.fn()
    render(<Chip onClick={onClick}>Growing</Chip>)

    await userEvent.click(screen.getByRole('button', { name: 'Growing' }))

    expect(onClick).toHaveBeenCalledOnce()
  })
})
