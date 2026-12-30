import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useSessionStore } from '../stores/session'
import { stubPushBrowser, type PushBrowser } from '../test/pushBrowser'
import { turnOffPushAtSignOut } from './pushAtSignOut'

let browser: PushBrowser
let stop: () => void

const signIn = (id: number) =>
  useSessionStore.getState().signIn(`token-${id}`, { id, fullName: 'Test Person' })

beforeEach(() => {
  browser = stubPushBrowser()
  browser.alreadyOn()
  signIn(1)
  stop = turnOffPushAtSignOut()
})

afterEach(() => {
  stop()
  vi.unstubAllGlobals()
})

describe('push messages on a shared phone (ATC-088)', () => {
  it('stops them when the user signs out', async () => {
    useSessionStore.getState().clear()
    await vi.waitFor(() => expect(browser.endpoint).toBeNull())
  })

  it('stops them when someone else signed in', async () => {
    signIn(2)
    await vi.waitFor(() => expect(browser.endpoint).toBeNull())
  })

  it('keeps them for the same user, also without internet', async () => {
    signIn(1)
    useSessionStore.getState().setAccessToken('token-1b')
    useSessionStore.getState().setUnreachable()
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(browser.endpoint).not.toBeNull()
  })

  it('never stands in the way of signing out', async () => {
    vi.stubGlobal('navigator', {
      serviceWorker: { getRegistration: () => Promise.reject(new Error('Test problem')) },
    })
    useSessionStore.getState().clear()
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(useSessionStore.getState().status).toBe('signedOut')
  })
})
