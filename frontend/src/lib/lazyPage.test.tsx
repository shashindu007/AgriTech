import { render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, expect, it, vi } from 'vitest'
import { ErrorPage } from '../app/pages/ErrorPage'
import { lazyPage } from './lazyPage'

function Greeting({ name = 'nobody' }: Readonly<{ name?: string }>) {
  return <h1>Hello {name}</h1>
}

/** Opens a page that is downloaded like this */
function open(lazy: ReturnType<typeof lazyPage>) {
  const router = createMemoryRouter([
    { path: '/', lazy, errorElement: <ErrorPage />, hydrateFallbackElement: <p>Waiting</p> },
  ])
  render(<RouterProvider router={router} />)
}

afterEach(() => {
  vi.restoreAllMocks()
})

it('downloads the page when it opens, and gives it its props', async () => {
  open(lazyPage(async () => ({ Greeting }), 'Greeting', { name: 'farmer' }))

  expect(screen.getByText('Waiting')).toBeInTheDocument()
  expect(await screen.findByRole('heading', { name: 'Hello farmer' })).toBeInTheDocument()
})

it('says so when the page cannot be downloaded', async () => {
  vi.spyOn(console, 'error').mockImplementation(() => {})
  vi.spyOn(console, 'warn').mockImplementation(() => {})
  open(
    lazyPage(async (): Promise<{ Greeting: typeof Greeting }> => {
      throw new TypeError('Failed to fetch dynamically imported module')
    }, 'Greeting'),
  )

  expect(
    await screen.findByRole('heading', { name: 'This page could not be downloaded' }),
  ).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Reload page' })).toBeInTheDocument()
})
