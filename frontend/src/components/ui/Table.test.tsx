import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Table, type TableColumn } from './Table'

type Price = { id: number; crop: string; price: string }

const columns: TableColumn<Price>[] = [
  { header: 'Crop', cell: (row) => row.crop },
  { header: 'Price', cell: (row) => row.price, align: 'end' },
]

const rows: Price[] = [
  { id: 1, crop: 'Beans', price: 'Rs 380 /kg' },
  { id: 2, crop: 'Carrot', price: 'Rs 290 /kg' },
]

describe('Table', () => {
  it('has a caption, column headers and one row per item', () => {
    render(<Table caption="Reference prices" columns={columns} rows={rows} rowKey={(r) => r.id} />)

    const table = screen.getByRole('table', { name: 'Reference prices' })
    expect(
      within(table)
        .getAllByRole('columnheader')
        .map((th) => th.textContent),
    ).toEqual(['Crop', 'Price'])
    expect(within(table).getAllByRole('row')).toHaveLength(3)
  })

  it('labels each cell with its column, for the phone layout', () => {
    render(<Table caption="Reference prices" columns={columns} rows={rows} rowKey={(r) => r.id} />)

    const cell = screen.getByRole('cell', { name: 'Rs 380 /kg' })
    expect(cell).toHaveAttribute('data-label', 'Price')
    expect(cell).toHaveAttribute('data-align', 'end')
  })

  it('keeps a wide table as tiles on bigger screens too', () => {
    const table = { caption: 'Prices', columns, rows, rowKey: (r: Price) => r.id }
    const { rerender } = render(<Table {...table} />)
    expect(screen.getByRole('table').className).not.toMatch(/wide/)

    rerender(<Table {...table} wide />)
    expect(screen.getByRole('table').className).toMatch(/wide/)
  })
})
