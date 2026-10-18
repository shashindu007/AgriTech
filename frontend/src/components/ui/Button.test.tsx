import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Button } from './Button'

describe('Button', () => {
  it('is a normal button that does not submit forms by default', () => {
    render(<Button>Save</Button>)

    const button = screen.getByRole('button', { name: 'Save' })
    expect(button).toHaveAttribute('type', 'button')
    expect(button).toHaveAttribute('data-variant', 'primary')
  })

  it('calls onClick when pressed', async () => {
    const onClick = vi.fn()
    render(<Button onClick={onClick}>Save</Button>)

    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(onClick).toHaveBeenCalledOnce()
  })

  it('does nothing when disabled', async () => {
    const onClick = vi.fn()
    render(
      <Button disabled onClick={onClick}>
        Save
      </Button>,
    )

    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(onClick).not.toHaveBeenCalled()
  })

  it('shows the icon circle only when asked, without changing the name', () => {
    const { container } = render(
      <>
        <Button withIcon>List my harvest</Button>
        <Button variant="secondary" withIcon>
          Add farm work
        </Button>
        <Button>Record harvest</Button>
      </>,
    )

    expect(screen.getByRole('button', { name: 'List my harvest' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add farm work' })).toHaveAttribute(
      'data-variant',
      'secondary',
    )
    expect(container.querySelectorAll('svg[aria-hidden="true"]')).toHaveLength(2)
  })
})
