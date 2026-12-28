// Helpers for the browser tests. All people, places and numbers are made up, and new in every run.
import { execFileSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import { expect, type Browser, type Locator, type Page } from '@playwright/test'

export type Person = {
  kind: 'Farmer' | 'Buyer or trader'
  /** The label of the district field, which is different for farmers and buyers */
  districtLabel: string
  name: string
  email: string
  password: string
}

/** Letters and numbers that no other run has, for names and email addresses */
export const newRunId = () => randomBytes(5).toString('hex')

export function newPerson(kind: Person['kind'], runId: string): Person {
  const farmer = kind === 'Farmer'
  const word = farmer ? 'farmer' : 'buyer'
  return {
    kind,
    districtLabel: farmer ? 'District of your farm' : 'Your district',
    name: `Test ${word} ${runId}`,
    email: `${word}-${runId}@example.com`,
    password: `a1${randomBytes(12).toString('hex')}`,
  }
}

/** A day in Sri Lanka as a date field needs it (2026-12-28); -90 is 90 days ago */
export function dayFromToday(days: number): string {
  const date = new Date(Date.now() + days * 24 * 60 * 60 * 1000)
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Colombo' }).format(date)
}

/** A separate browser, as on another person's phone: English, and no request leaves this computer */
export async function openBrowserFor(browser: Browser): Promise<Page> {
  const context = await browser.newContext()
  await context.addInitScript(() => {
    localStorage.setItem(
      'agritech-preferences',
      JSON.stringify({ state: { language: 'en', areaUnit: '' }, version: 0 }),
    )
  })
  // Map pictures come from OpenStreetMap, which a test must not load
  await context.route(
    (url) => url.hostname !== 'localhost',
    (route) => route.abort(),
  )
  return context.newPage()
}

export async function registerAndSignIn(page: Page, person: Person) {
  await page.goto('/register')
  await page.getByRole('radio', { name: person.kind }).check()
  await page.getByLabel('Your name', { exact: true }).fill(person.name)
  await page.getByLabel('Email address', { exact: true }).fill(person.email)
  await page.getByLabel('Password', { exact: true }).fill(person.password)
  await page.getByLabel(person.districtLabel, { exact: true }).selectOption('Kandy')
  await page.getByRole('button', { name: 'Create account' }).click()

  await expect(page.getByText('Your account is ready')).toBeVisible()
  await page.getByLabel('Email address', { exact: true }).fill(person.email)
  await page.getByLabel('Password', { exact: true }).fill(person.password)
  await page.getByRole('main').getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL('/')
}

/** The box with this heading, for example one crop or one listing */
export const card = (page: Page, title: string): Locator =>
  page.locator('section').filter({ has: page.getByRole('heading', { name: title, exact: true }) })

/** The value next to a label in a list of facts, for example "Available" */
export const fact = (within: Page | Locator, label: string): Locator =>
  within.locator('dt').getByText(label, { exact: true }).locator('xpath=following-sibling::dd')

/**
 * Adds a crop to the master list. Only administrators can do this in the app, and a new database has
 * no administrator, so it goes straight into the throw-away database of compose.e2e.yaml.
 */
export function addCropToMasterList(name: string) {
  if (!/^[\w ]+$/.test(name)) throw new Error(`Use only letters and numbers: ${name}`)
  const docker = fileURLToPath(new URL('../../infra/docker/', import.meta.url))
  execFileSync(
    'docker',
    [
      ...['compose', '-f', 'compose.local.yaml', '-f', 'compose.e2e.yaml'],
      ...['--env-file', '.env.example', 'exec', '-T', 'postgres'],
      ...['psql', '-U', 'postgres', '-d', 'agritech', '-v', 'ON_ERROR_STOP=1', '-c'],
      `INSERT INTO agritech.crops (name_en, category) VALUES ('${name}', 'VEGETABLE')`,
    ],
    { cwd: docker, stdio: 'pipe' },
  )
}

/**
 * Keeps every answer that the server sends to this page. Looking at the screen is not enough for
 * privacy: a hidden value in an answer is also a leak.
 */
export function recordAnswers(page: Page) {
  const answers: Promise<{ path: string; body: string }>[] = []
  page.on('response', (response) => {
    const path = new URL(response.url()).pathname
    if (!path.startsWith('/api/')) return
    answers.push(
      response.text().then(
        (body) => ({ path, body }),
        // The page was left before the answer arrived, so nobody saw it
        () => ({ path, body: '' }),
      ),
    )
  })
  return () => Promise.all(answers)
}
