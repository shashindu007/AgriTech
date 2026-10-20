import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createRef } from 'react'
import { describe, expect, it } from 'vitest'
import { Input } from './Input'

describe('Input', () => {
  it('has a visible label connected to the field', async () => {
    render(<Input label="Quantity (kg)" />)

    const input = screen.getByLabelText('Quantity (kg)')
    await userEvent.type(input, '400')

    expect(input).toHaveValue('400')
    expect(input).not.toHaveAttribute('aria-invalid')
  })

  it('connects the hint to the field', () => {
    render(<Input label="Area" hint="In square metres" />)

    expect(screen.getByLabelText('Area')).toHaveAccessibleDescription('In square metres')
  })

  it('shows the error and marks the field as invalid', () => {
    render(<Input label="Quantity (kg)" hint="Whole kg" error="Enter a quantity above 0." />)

    const input = screen.getByLabelText('Quantity (kg)')
    expect(input).toHaveAttribute('aria-invalid', 'true')
    expect(input).toHaveAccessibleDescription('Whole kg Enter a quantity above 0.')
    expect(screen.getByText('Enter a quantity above 0.')).toBeInTheDocument()
  })

  it('passes the ref to the input (for React Hook Form)', () => {
    const ref = createRef<HTMLInputElement>()
    render(<Input label="Name" ref={ref} />)

    expect(ref.current).toBe(screen.getByLabelText('Name'))
  })
})
