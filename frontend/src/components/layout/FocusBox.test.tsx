import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it } from 'vitest'
import { FocusBox } from './FocusBox'

function Example({ keepsButton = false }: Readonly<{ keepsButton?: boolean }>) {
  const [open, setOpen] = useState(false)
  return (
    <FocusBox shown={open} data-testid="box">
      {(!open || keepsButton) && <button onClick={() => setOpen(true)}>Open</button>}
      {open && <button onClick={() => setOpen(false)}>Close</button>}
    </FocusBox>
  )
}

describe('FocusBox (ATC-105)', () => {
  it('leaves the focus alone when the page opens', () => {
    render(<Example />)

    expect(document.body).toHaveFocus()
  })

  it('takes the focus when the button that was used is gone, both ways', async () => {
    render(<Example />)

    await userEvent.click(screen.getByRole('button', { name: 'Open' }))
    expect(screen.getByTestId('box')).toHaveFocus()

    // The next Tab goes on inside the box, not at the top of the page
    await userEvent.tab()
    expect(screen.getByRole('button', { name: 'Close' })).toHaveFocus()

    await userEvent.keyboard('{Enter}')
    expect(screen.getByTestId('box')).toHaveFocus()
  })

  it('does not take the focus from something that has it', async () => {
    render(<Example keepsButton />)

    await userEvent.click(screen.getByRole('button', { name: 'Open' }))

    expect(screen.getByRole('button', { name: 'Open' })).toHaveFocus()
  })
})
