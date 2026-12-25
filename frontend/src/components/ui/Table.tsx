import type { ReactNode } from 'react'
import styles from './Table.module.css'

export type TableColumn<Row> = {
  /** Column title, also shown before each value on a phone */
  header: string
  /** What to show in this column for one row */
  cell: (row: Row) => ReactNode
  /** Puts numbers (prices, quantities) on the right */
  align?: 'start' | 'end'
}

type TableProps<Row> = {
  /** Short title of the table, read by screen readers (and shown if showCaption) */
  caption: string
  showCaption?: boolean
  /** For many columns: the rows stay tiles on a tablet too, until the screen is 1200px wide */
  wide?: boolean
  columns: TableColumn<Row>[]
  rows: Row[]
  /** A unique key for each row, for example its ID */
  rowKey: (row: Row) => string | number
}

/**
 * Data table. On a PC it is a normal table. On a phone each row becomes a tile with
 * "Header: value" lines, so the page never scrolls sideways (docs/rules/frontend.md).
 */
export function Table<Row>({
  caption,
  showCaption = false,
  wide = false,
  columns,
  rows,
  rowKey,
}: TableProps<Row>) {
  return (
    <table className={wide ? `${styles.table} ${styles.wide}` : styles.table}>
      <caption className={showCaption ? styles.caption : 'visually-hidden'}>{caption}</caption>
      <thead>
        <tr>
          {columns.map((column) => (
            <th key={column.header} scope="col" data-align={column.align ?? 'start'}>
              {column.header}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {rows.map((row) => (
          <tr key={rowKey(row)}>
            {columns.map((column) => (
              <td
                key={column.header}
                data-label={column.header}
                data-align={column.align ?? 'start'}
              >
                {column.cell(row)}
              </td>
            ))}
          </tr>
        ))}
      </tbody>
    </table>
  )
}
