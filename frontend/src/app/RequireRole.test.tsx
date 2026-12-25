import { act, cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'
import { useSessionStore } from '../stores/session'
import { RequireRole } from './RequireRole'

/** A page that keeps something in its own memory, as a form or a loaded list does */
function CountingPage() {
  const [clicks, setClicks] = useState(0)
  return <button onClick={() => setClicks(clicks + 1)}>Clicked {clicks}</button>
}

/** Made-up people (docs/rules/README.md) */
const farmerA = { id: 7, fullName: 'Farmer A', roles: ['FARMER'] }
const farmerB = { id: 8, fullName: 'Farmer B', roles: ['FARMER'] }

function renderFarmPage() {
  const router = createMemoryRouter(
    [
      {
        element: <RequireRole roles={['FARMER']} />,
        children: [{ path: 'farm', element: <CountingPage /> }],
      },
    ],
    { initialEntries: ['/farm'] },
  )
  render(<RouterProvider router={router} />)
}

afterEach(() => {
  cleanup()
  useSessionStore.getState().clear()
})

describe('RequireRole', () => {
  it('starts the page again when another user with the same role signs in in another tab', async () => {
    useSessionStore.getState().signIn('token-a', farmerA)
    renderFarmPage()
    await userEvent.click(screen.getByRole('button', { name: 'Clicked 0' }))
    expect(screen.getByRole('button', { name: 'Clicked 1' })).toBeInTheDocument()

    act(() => useSessionStore.getState().signIn('token-b', farmerB))

    expect(screen.getByRole('button', { name: 'Clicked 0' })).toBeInTheDocument()
  })

  it('keeps the page when the same user only gets a new token', async () => {
    useSessionStore.getState().signIn('token-a', farmerA)
    renderFarmPage()
    await userEvent.click(screen.getByRole('button', { name: 'Clicked 0' }))

    act(() => useSessionStore.getState().signIn('token-a2', farmerA))

    expect(screen.getByRole('button', { name: 'Clicked 1' })).toBeInTheDocument()
  })
})
