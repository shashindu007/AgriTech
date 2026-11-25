import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createRef } from 'react'
import { describe, expect, it } from 'vitest'
import { Select } from './Select'

function Crops(props: Partial<Parameters<typeof Select>[0]>) {
  return (
    <Select label="Crop" {...props}>
      <option value="">All crops</option>
      <option value="3">Beans</option>
    </Select>
  )
}

describe('Select', () => {
  it('has a visible label connected to the list', async () => {
    render(<Crops />)

    const select = screen.getByLabelText('Crop')
    await userEvent.selectOptions(select, 'Beans')

    expect(select).toHaveValue('3')
    expect(select).not.toHaveAttribute('aria-invalid')
  })

  it('shows the error and marks the list as invalid', () => {
    render(<Crops hint="Only crops with prices" error="Choose a crop." />)

    const select = screen.getByLabelText('Crop')
    expect(select).toHaveAttribute('aria-invalid', 'true')
    expect(select).toHaveAccessibleDescription('Only crops with prices Choose a crop.')
  })

  it('passes the ref to the select (for React Hook Form)', () => {
    const ref = createRef<HTMLSelectElement>()
    render(<Crops ref={ref} />)

    expect(ref.current).toBe(screen.getByLabelText('Crop'))
  })
})
