import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../../../stores/session'
import { accessibilityProblems } from '../../../test/axe'
import { unsubscribeRoutes } from '..'

let status: number
let requests: string[]

beforeEach(() => {
  status = 204
  requests = []
  useSessionStore.getState().clear()
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    requests.push(`${init?.method} ${path}`)
    return status === 204
      ? new Response(null, { status })
      : Response.json({ code: 'PROBLEM' }, { status })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function renderPage(address = '/unsubscribe#code=a-b_1') {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider
        router={createMemoryRouter(unsubscribeRoutes, { initialEntries: [address] })}
      />
    </QueryClientProvider>,
  )
}

const stopButton = () => screen.findByRole('button', { name: 'Stop all emails' })

describe('The link that stops emails (ATC-087)', () => {
  it('stops them with one button, without signing in', async () => {
    renderPage()
    const button = await stopButton()
    expect(requests).toEqual([])
    expect(await accessibilityProblems()).toEqual([])

    await userEvent.click(button)

    expect(await screen.findByText('You get no more emails about news')).toBeVisible()
    expect(requests).toEqual(['POST /api/notifications/unsubscribe?code=a-b_1'])
    expect(button).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open notification settings' })).toHaveAttribute(
      'href',
      '/notifications/settings',
    )
    expect(await accessibilityProblems()).toEqual([])
  })

  it('says so when the link is not complete, without asking the server', async () => {
    renderPage('/unsubscribe')

    expect(await screen.findByText('This link does not work')).toBeVisible()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(requests).toEqual([])
  })

  it('says so when nobody has this code', async () => {
    status = 404
    renderPage()
    await userEvent.click(await stopButton())

    expect(await screen.findByText('This link does not work')).toBeVisible()
  })

  it('can be tried again after a problem', async () => {
    status = 500
    renderPage()
    await userEvent.click(await stopButton())
    expect(await screen.findByText(/The emails were not stopped/)).toBeVisible()

    status = 204
    await userEvent.click(await stopButton())
    expect(await screen.findByText('You get no more emails about news')).toBeVisible()
  })
})
