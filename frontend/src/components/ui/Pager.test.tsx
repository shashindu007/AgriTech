import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Pager } from './Pager'

const labels = { nav: 'Pages', previous: 'Previous', next: 'Next', status: 'Page 1 of 3' }

describe('Pager', () => {
  it('is hidden when everything fits on one page', () => {
    const { container } = render(
      <Pager page={0} totalPages={1} onChange={vi.fn()} labels={labels} />,
    )

    expect(container).toBeEmptyDOMElement()
  })

  it('moves one page at a time and cannot go before the first page', async () => {
    const onChange = vi.fn()
    render(<Pager page={0} totalPages={3} onChange={onChange} labels={labels} />)

    expect(screen.getByRole('navigation', { name: 'Pages' })).toBeInTheDocument()
    expect(screen.getByText('Page 1 of 3')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Next' }))
    expect(onChange).toHaveBeenCalledWith(1)
  })

  it('cannot go past the last page', () => {
    render(<Pager page={2} totalPages={3} onChange={vi.fn()} labels={labels} />)

    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
  })
})
