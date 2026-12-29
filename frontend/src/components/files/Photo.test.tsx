import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Photo } from './Photo'

describe('Photo', () => {
  it('says that the photo cannot be shown when the storage does not answer', () => {
    render(<Photo src="/first-link" alt="Test beans" />)

    fireEvent.error(screen.getByRole('img', { name: 'Test beans' }))

    expect(screen.queryByRole('img')).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The photo cannot be shown now.')
  })

  it('tries again when it gets a new link', () => {
    const { rerender } = render(<Photo src="/first-link" alt="Test beans" />)
    fireEvent.error(screen.getByRole('img'))

    rerender(<Photo src="/second-link" alt="Test beans" />)

    expect(screen.getByRole('img')).toHaveAttribute('src', '/second-link')
  })
})
