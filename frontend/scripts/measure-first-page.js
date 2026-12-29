// How long a slow phone waits until the first page can be used (ATC-104, docs/performance.md).
// Opens the app of the load test (load-tests/README.md) and prints a table.
import { chromium } from '@playwright/test'

const ADDRESS = process.env.ADDRESS ?? 'http://localhost:3100'
const PASSWORD = process.env.PASSWORD
const MOST_SECONDS = 3
const TIMES = 7

// A slow 4G connection, and a processor 4 times slower than this computer
const NETWORK = {
  offline: false,
  latency: 150,
  downloadThroughput: 1_600_000 / 8,
  uploadThroughput: 750_000 / 8,
}
const PROCESSOR = 4

/** The first pages people open, and what must be there before they can use one */
const PAGES = [
  { name: 'Home, not signed in', path: '/', ready: 'main a, main button' },
  { name: 'Market, a buyer', path: '/market', who: 'buyer', ready: 'main li h2, main li h3' },
  { name: 'My farm, a farmer', path: '/farm', who: 'farmer', ready: 'main button' },
]

/** The people of seed.sql: the first one of each kind uses English, the second one Sinhala */
const LANGUAGES = [
  { name: 'English', code: 'en', person: 1 },
  { name: 'Sinhala', code: 'si', person: 2 },
]

/** @returns seconds until the page can be used, on a phone that never opened the website before */
async function openOnce(browser, { path, who, ready }, { code, person }) {
  const context = await browser.newContext({ viewport: { width: 360, height: 740 } })
  if (who) {
    const answer = await context.request.post(`${ADDRESS}/api/accounts/sign-in`, {
      data: { email: `load-${who}-${person}@example.com`, password: PASSWORD },
    })
    if (!answer.ok()) throw new Error(`Sign-in failed: ${answer.status()}`)
  }
  const page = await context.newPage()
  await page.addInitScript((language) => {
    const saved = { state: { language, areaUnit: '' }, version: 0 }
    localStorage.setItem('agritech-preferences', JSON.stringify(saved))
  }, code)
  // The browser itself is already open, as on a phone in use
  await page.goto(`${ADDRESS}/favicon.svg`)
  const slow = await context.newCDPSession(page)
  await slow.send('Network.enable')
  await slow.send('Network.emulateNetworkConditions', NETWORK)
  await slow.send('Emulation.setCPUThrottlingRate', { rate: PROCESSOR })

  await page.goto(ADDRESS + path, { waitUntil: 'commit' })
  // The page looks at every frame, and counts from the moment the address was opened. Waiting for
  // a locator looks only every half second.
  const usable = await page.waitForFunction(
    (selector) => {
      const shown = [...document.querySelectorAll(selector)].some((part) => part.checkVisibility())
      return shown && performance.now()
    },
    ready,
    { polling: 'raf', timeout: 60_000 },
  )
  const seconds = (await usable.jsonValue()) / 1000
  await context.close()
  return seconds
}

const browser = await chromium.launch()
console.log(`### The first page on a slow phone\n\nTarget: ${MOST_SECONDS} seconds\n`)
console.log(
  '| Page | Language | Middle | Fastest | Slowest | Fast enough |\n|---|---|---|---|---|---|',
)
for (const page of PAGES) {
  for (const language of LANGUAGES) {
    const times = []
    for (let time = 0; time < TIMES; time++) times.push(await openOnce(browser, page, language))
    times.sort((a, b) => a - b)
    const middle = times[Math.floor(TIMES / 2)]
    const cells = [middle, times[0], times[TIMES - 1]].map((seconds) => `${seconds.toFixed(1)} s`)
    const enough = middle <= MOST_SECONDS ? 'yes' : '**no**'
    console.log(`| ${page.name} | ${language.name} | ${cells.join(' | ')} | ${enough} |`)
  }
}
await browser.close()
