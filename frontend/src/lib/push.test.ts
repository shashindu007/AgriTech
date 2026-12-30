import { afterEach, describe, expect, it, vi } from 'vitest'
import { SERVER_KEY, stubPushBrowser } from '../test/pushBrowser'
import { readPush, turnOffPush, turnOnPush } from './push'

const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Safari/604.1'
const MAC = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) Safari/605.1.15'

afterEach(() => vi.unstubAllGlobals())

function openWithoutPush(userAgent: string, { touch = 0, homeScreen = false } = {}) {
  vi.stubGlobal('navigator', { userAgent, maxTouchPoints: touch })
  vi.stubGlobal('matchMedia', () => ({ matches: homeScreen }))
}

describe('push messages in the browser (ATC-088)', () => {
  it('never asks the user only to see how it is', async () => {
    const browser = stubPushBrowser()

    expect(await readPush(SERVER_KEY)).toEqual({ state: 'off' })
    expect(browser.timesAsked).toBe(0)
  })

  it('turns on and off', async () => {
    const browser = stubPushBrowser()

    const device = await turnOnPush(SERVER_KEY)
    expect(device.state).toBe('on')
    expect(device.subscription?.endpoint).toBe('https://push.test/new')
    expect((await readPush(SERVER_KEY)).state).toBe('on')

    expect(await turnOffPush()).toBe('https://push.test/new')
    expect(browser.endpoint).toBeNull()
    expect(await readPush(SERVER_KEY)).toEqual({ state: 'off' })
    expect(await turnOffPush()).toBeUndefined()
  })

  it('knows a "no" from no answer', async () => {
    stubPushBrowser('denied')
    expect(await turnOnPush(SERVER_KEY)).toEqual({ state: 'blocked' })
    expect(await readPush(SERVER_KEY)).toEqual({ state: 'blocked' })

    stubPushBrowser('default')
    expect(await turnOnPush(SERVER_KEY)).toEqual({ state: 'off' })
  })

  it('subscribes again when the server has a new key', async () => {
    const browser = stubPushBrowser()
    browser.alreadyOn()
    expect((await readPush(SERVER_KEY)).subscription?.endpoint).toBe('https://push.test/before')

    browser.alreadyOn('BOlderServerKey1')
    const device = await readPush(SERVER_KEY)
    expect(device).toMatchObject({
      state: 'on',
      subscription: { endpoint: 'https://push.test/new' },
    })
    expect(browser.keyUsed).toBe(SERVER_KEY)
    expect(browser.timesAsked).toBe(0)
  })

  it('tells an iPhone or iPad to use the home screen', async () => {
    openWithoutPush(IPHONE)
    expect(await readPush(SERVER_KEY)).toEqual({ state: 'needsHomeScreen' })
    openWithoutPush(MAC, { touch: 5 })
    expect(await readPush(SERVER_KEY)).toEqual({ state: 'needsHomeScreen' })

    // Already there, so this iPhone is too old
    openWithoutPush(IPHONE, { homeScreen: true })
    expect(await readPush(SERVER_KEY)).toEqual({ state: 'unsupported' })
    openWithoutPush(MAC)
    expect(await readPush(SERVER_KEY)).toEqual({ state: 'unsupported' })
    expect(await turnOffPush()).toBeUndefined()
  })
})
