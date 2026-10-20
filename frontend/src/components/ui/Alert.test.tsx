import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Alert } from './Alert'

describe('Alert', () => {
  it('shows a warning as a status message with its title', () => {
    render(<Alert title="Weather alert">Heavy rain risk tomorrow afternoon</Alert>)

    const alert = screen.getByRole('status')
    expect(alert).toHaveAttribute('data-tone', 'warning')
    expect(alert).toHaveTextContent('Weather alert')
    expect(alert).toHaveTextContent('Heavy rain risk tomorrow afternoon')
  })

  it('reads errors out at once (role alert)', () => {
    render(<Alert tone="error">Could not save the plot.</Alert>)

    expect(screen.getByRole('alert')).toHaveTextContent('Could not save the plot.')
  })

  it('shows success messages', () => {
    render(<Alert tone="success">Plot saved.</Alert>)

    expect(screen.getByRole('status')).toHaveAttribute('data-tone', 'success')
  })
})
