// The most important journey of the app (ATC-105): a farmer records a harvest and sells a part of it to
// a buyer. Both people are signed in at the same time, each in their own browser.
import { expect, test, type Page } from '@playwright/test'
import {
  addCropToMasterList,
  card,
  dayFromToday,
  fact,
  newPerson,
  newRunId,
  openBrowserFor,
  recordAnswers,
  registerAndSignIn,
} from './support.ts'

/** What only the farmer may see. Made up: the point is in the Kandy district, not on a real farm. */
const PRIVATE = {
  phone: '0770000123',
  village: 'Testvillage',
  latitude: '7.291234',
  longitude: '80.641234',
}

test('a farmer sells a part of a harvest to a buyer', async ({ browser }) => {
  const runId = newRunId()
  const crop = `Test beans ${runId}`
  const farmer = newPerson('Farmer', runId)
  const buyer = newPerson('Buyer or trader', runId)
  addCropToMasterList(crop)

  const farmerPage = await openBrowserFor(browser)
  const buyerPage = await openBrowserFor(browser)
  const answersToBuyer = recordAnswers(buyerPage)

  await test.step('both create an account and sign in', async () => {
    await Promise.all([registerAndSignIn(farmerPage, farmer), registerAndSignIn(buyerPage, buyer)])
  })

  await test.step('the farmer saves a phone number and a village', async () => {
    await farmerPage.goto('/profile')
    const details = card(farmerPage, 'Farmer details')
    await details.getByRole('button', { name: 'Change details' }).click()
    await details.getByLabel('Phone number (optional)').fill(PRIVATE.phone)
    await details.getByLabel('Village or town (optional)').fill(PRIVATE.village)
    await details.getByRole('button', { name: 'Save', exact: true }).click()
    await expect(details.getByText(PRIVATE.village)).toBeVisible()
  })

  await test.step('the farmer adds a farm and a plot', async () => {
    await farmerPage.goto('/farm')
    await farmerPage.getByRole('button', { name: 'Add a farm' }).click()
    await farmerPage.getByLabel('Farm name').fill('Test farm')
    await farmerPage.getByLabel('District', { exact: true }).selectOption('Kandy')
    await farmerPage.getByRole('button', { name: 'Save farm' }).click()

    await farmerPage.getByRole('button', { name: 'Add a plot' }).click()
    await farmerPage.getByLabel('Plot name').fill('North field')
    await farmerPage.getByLabel('Area', { exact: true }).fill('1.5')
    await farmerPage.getByLabel('Latitude', { exact: true }).fill(PRIVATE.latitude)
    await farmerPage.getByLabel('Longitude', { exact: true }).fill(PRIVATE.longitude)
    await farmerPage.getByRole('button', { name: 'Save plot' }).click()
    await expect(farmerPage.getByText('Place saved. Only you can see it.')).toBeVisible()
  })

  await test.step('the farmer plans a crop, then saves a cost and a harvest', async () => {
    await farmerPage.goto('/farm/crops')
    await farmerPage.getByRole('button', { name: 'Plan a crop' }).click()
    await farmerPage.getByLabel('Plot', { exact: true }).selectOption('North field')
    await farmerPage.getByLabel('Crop', { exact: true }).selectOption(crop)
    await farmerPage.getByLabel('Planting date').fill(dayFromToday(-90))
    await farmerPage.getByLabel('Expected harvest date').fill(dayFromToday(0))
    await farmerPage.getByRole('button', { name: 'Save crop' }).click()

    const growing = card(farmerPage, crop)
    await growing.getByRole('button', { name: 'Costs' }).click()
    await growing.getByLabel('Cost type').selectOption('Seeds')
    await growing.getByLabel('Amount in Rs').fill('2000')
    await growing.getByRole('button', { name: 'Save cost' }).click()
    await expect(growing.getByText('The cost is saved.')).toBeVisible()
    await growing.getByRole('button', { name: 'Close' }).click()

    await growing.getByRole('button', { name: 'Harvest', exact: true }).click()
    await growing.getByLabel('Quantity harvested').fill('100')
    await growing.getByLabel('Unit', { exact: true }).selectOption('Kilogram')
    await growing.getByRole('button', { name: 'Save harvest' }).click()
    await expect(growing.getByText('The harvest is saved.')).toBeVisible()
  })

  await test.step('the farmer lists the harvest for sale', async () => {
    await farmerPage.goto('/market/listings')
    await farmerPage.getByRole('button', { name: 'Create a listing' }).click()
    await farmerPage.getByLabel('Harvest', { exact: true }).selectOption({ index: 1 })
    await farmerPage.getByLabel('Quantity to sell (Kilogram)').fill('100')
    await farmerPage.getByRole('button', { name: 'Save draft' }).click()

    const listing = card(farmerPage, crop)
    await expect(listing.getByText('Draft', { exact: true })).toBeVisible()
    await listing.getByRole('button', { name: 'Publish' }).click()
    await expect(listing.getByText('Active', { exact: true })).toBeVisible()
  })

  await test.step('the buyer finds the listing and makes an offer', async () => {
    await findInMarket(buyerPage, crop)
    await buyerPage.getByRole('link', { name: `See details: ${crop}` }).click()
    await expect(fact(buyerPage, 'Available')).toHaveText('100 Kilogram')
    await expect(fact(buyerPage, 'District')).toHaveText('Kandy')

    await buyerPage.getByRole('button', { name: `Make an offer: ${crop}` }).click()
    await buyerPage.getByLabel('Your price for 1 Kilogram (Rs)').fill('150')
    await buyerPage.getByLabel('Quantity (Kilogram)').fill('40')
    await buyerPage.getByLabel('Last day of your offer').fill(dayFromToday(3))
    await expect(buyerPage.getByText('Rs 6,000')).toBeVisible()
    await buyerPage.getByLabel('I have read these terms and agree to them.').check()
    await buyerPage.getByRole('button', { name: 'Send offer' }).click()
    await expect(buyerPage.getByText('Your offer was sent.')).toBeVisible()
  })

  await test.step('the farmer accepts the offer, and less is left to sell', async () => {
    await farmerPage.getByRole('link', { name: `See offers: ${crop}` }).click()
    await farmerPage.getByRole('button', { name: 'Accept offer 1' }).click()
    await farmerPage.getByRole('button', { name: 'I agree to the terms, accept' }).click()
    await expect(farmerPage.getByText('You accepted offer 1.')).toBeVisible()

    await farmerPage.goto('/market/listings')
    await expect(fact(card(farmerPage, crop), 'Available')).toHaveText('60 of 100 Kilogram')
    await findInMarket(buyerPage, crop)
    await expect(fact(card(buyerPage, crop), 'Available')).toHaveText('60 Kilogram')
  })

  await test.step('they agree on the collection date', async () => {
    await openOrder(farmerPage, crop)
    await farmerPage.getByLabel('Collection date', { exact: true }).fill(dayFromToday(1))
    await farmerPage.getByRole('button', { name: 'Send this date' }).click()
    await expect(farmerPage.getByText('Your date was saved.')).toBeVisible()

    await openOrder(buyerPage, crop)
    await buyerPage.getByRole('button', { name: 'Confirm this date' }).click()
    await expect(buyerPage.getByText('You confirmed the collection date.')).toBeVisible()
  })

  await test.step('they agree on the final quantity, which completes the sale', async () => {
    await farmerPage.reload()
    await farmerPage.getByLabel('Final quantity (Kilogram)').fill('38')
    await farmerPage.getByRole('button', { name: 'Send this quantity' }).click()
    await expect(farmerPage.getByText('The final quantity was saved.')).toBeVisible()

    await buyerPage.reload()
    await expect(fact(buyerPage, 'Final total')).toHaveText('Rs 5,700')
    await buyerPage.getByRole('button', { name: 'Confirm and complete' }).click()
    await expect(buyerPage.getByText('The sale is completed.')).toBeVisible()
  })

  await test.step('the sale is in the income of the farmer', async () => {
    // The server adds it a moment after the sale is completed, so the page is opened until it is there
    await expect(async () => {
      await farmerPage.goto('/farm/income')
      const income = farmerPage.getByRole('list', { name: 'Saved income' }).getByRole('listitem')
      await expect(income).toHaveCount(1, { timeout: 3_000 })
      await expect(income).toContainText('Rs 5,700')
      await expect(income).toContainText('Sold in the app')
    }).toPass({ timeout: 30_000 })

    await farmerPage.goto('/farm/costs')
    const result = card(farmerPage, crop)
    await expect(result.getByText('Rs 3,700 more than you spent')).toBeVisible()
    await expect(result.getByText('Estimate', { exact: true })).toBeVisible()
  })

  await test.step('the server never sent private details of the farmer to the buyer', async () => {
    const answers = await answersToBuyer()
    // Make sure that the important answers were really looked at
    for (const path of [
      /^\/api\/marketplace\/listings$/,
      /^\/api\/marketplace\/listings\/\d+$/,
      /^\/api\/marketplace\/orders\/\d+$/,
    ]) {
      expect(answers.some((answer) => path.test(answer.path) && answer.body.includes(crop))).toBe(
        true,
      )
    }
    const secrets = {
      name: farmer.name,
      email: farmer.email,
      // Without the first 0, because the server saves it as +94 77...
      phone: PRIVATE.phone.slice(1),
      village: PRIVATE.village,
      latitude: PRIVATE.latitude,
      longitude: PRIVATE.longitude,
    }
    for (const { path, body } of answers) {
      for (const [what, secret] of Object.entries(secrets)) {
        expect(body.includes(secret), `${path} shows the ${what} of the farmer`).toBe(false)
      }
    }
  })
})

async function findInMarket(page: Page, crop: string) {
  await page.goto('/market')
  await page.getByLabel('Search by crop or variety').fill(crop)
  await page.getByRole('button', { name: 'Search', exact: true }).click()
  await expect(page.getByText('1 listing found')).toBeVisible()
}

async function openOrder(page: Page, crop: string) {
  await page.goto('/market/orders')
  await page.getByRole('link', { name: `See order: ${crop}` }).click()
  await expect(page.getByRole('heading', { name: 'What you agreed' })).toBeVisible()
}
