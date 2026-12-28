import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Button } from './Button'
import { PageHeader } from './PageHeader'

describe('PageHeader', () => {
  it('names the browser tab after the page, until the page closes', () => {
    const { rerender, unmount } = render(<PageHeader title="Prices" />)
    expect(document.title).toBe('Prices · AgriTech Connect')

    rerender(<PageHeader title="Market" />)
    expect(document.title).toBe('Market · AgriTech Connect')

    unmount()
    expect(document.title).toBe('AgriTech Connect')
  })

  it('shows the title as the page heading with the extra lines and actions', () => {
    render(
      <PageHeader
        eyebrow="සුබ උදෑසනක්"
        title="Good morning, Nimal"
        subtitle="Thursday 15 October · Anuradhapura"
        actions={<Button withIcon>List my harvest</Button>}
      />,
    )

    expect(
      screen.getByRole('heading', { level: 1, name: 'Good morning, Nimal' }),
    ).toBeInTheDocument()
    expect(screen.getByText('සුබ උදෑසනක්')).toBeInTheDocument()
    expect(screen.getByText('Thursday 15 October · Anuradhapura')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'List my harvest' })).toBeInTheDocument()
  })

  it('works with only a title', () => {
    render(<PageHeader title="Prices" />)

    expect(screen.getByRole('heading', { level: 1, name: 'Prices' })).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
