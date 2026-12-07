import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createRef } from 'react'
import { describe, expect, it } from 'vitest'
import { Textarea } from './Textarea'

describe('Textarea', () => {
  it('has a visible label connected to the field and keeps new lines', async () => {
    render(<Textarea label="Steps" />)

    const field = screen.getByLabelText('Steps')
    await userEvent.type(field, 'Step 1{enter}Step 2')

    expect(field).toHaveValue('Step 1\nStep 2')
    expect(field).not.toHaveAttribute('aria-invalid')
  })

  it('shows the error and marks the field as invalid', () => {
    render(<Textarea label="Steps" hint="One step per line" error="Enter the text." />)

    const field = screen.getByLabelText('Steps')
    expect(field).toHaveAttribute('aria-invalid', 'true')
    expect(field).toHaveAccessibleDescription('One step per line Enter the text.')
  })

  it('passes the ref to the field (for React Hook Form)', () => {
    const ref = createRef<HTMLTextAreaElement>()
    render(<Textarea label="Reason" ref={ref} />)

    expect(ref.current).toBe(screen.getByLabelText('Reason'))
  })
})
