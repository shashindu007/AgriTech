// Example tests, kept so `npm test` has something to run and new members
// have a working pattern to copy for their own feature tests.
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import App from './App'

describe('App', () => {
  it('renders the start page', () => {
    render(<App />)

    expect(screen.getByRole('heading', { level: 1, name: 'Get started' })).toBeInTheDocument()
  })

  it('increments the counter on click', async () => {
    const user = userEvent.setup()
    render(<App />)

    await user.click(screen.getByRole('button', { name: /count is 0/i }))

    expect(screen.getByRole('button', { name: /count is 1/i })).toBeInTheDocument()
  })

  it('opens external links safely in a new tab', () => {
    render(<App />)

    const externalLinks = screen
      .getAllByRole('link')
      .filter((link) => link.getAttribute('target') === '_blank')

    expect(externalLinks.length).toBeGreaterThan(0)
    for (const link of externalLinks) {
      expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    }
  })
})
