import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Crop, District, Unit, Variety } from '../api/queries'
import { adminRoutes } from '../routes'

const BASE = '/api/admin/master-lists'

const beans: Crop = {
  id: 3,
  nameEn: 'Beans',
  nameSi: 'බෝංචි',
  category: 'VEGETABLE',
  defaultUnitId: 5,
  active: true,
}
const okra: Crop = { id: 4, nameEn: 'Okra', nameSi: 'බණ්ඩක්කා', category: 'VEGETABLE', active: false }
const kilogram: Unit = {
  id: 5,
  code: 'KG',
  kind: 'WEIGHT',
  toBaseFactor: 1,
  nameEn: 'Kilogram',
  nameSi: 'කිලෝග්‍රෑම්',
  active: true,
}
const colombo: District = {
  id: 1,
  nameEn: 'Colombo',
  nameSi: 'කොළඹ',
  nameTa: 'கொழும்பு',
  province: 'Western',
  active: true,
}
const greenBeans: Variety = { id: 9, cropId: 3, nameEn: 'Green', active: true }

type Call = { method: string; path: string; body: unknown }

let calls: Call[]
/** Answers for "METHOD path". A missing answer is a test mistake, so it fails loudly. */
let answers: Record<string, () => Response>

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

beforeEach(() => {
  calls = []
  answers = {
    [`GET ${BASE}/crops`]: () => json(200, [okra, beans]),
    [`GET ${BASE}/units`]: () => json(200, [kilogram]),
    [`GET ${BASE}/districts`]: () => json(200, [colombo]),
    [`GET ${BASE}/crops/3/varieties`]: () => json(200, [greenBeans]),
    'GET /api/shared/units': () => json(200, [kilogram]),
  }
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const body = init?.body ? JSON.parse(String(init.body)) : undefined
    calls.push({ method, path: String(path), body })
    const answer = answers[`${method} ${String(path)}`]
    if (!answer) {
      throw new Error(`No answer for ${method} ${String(path)}`)
    }
    return answer()
  })
})

function renderPage(url = '/master-lists') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(adminRoutes, { initialEntries: [url] })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

const sent = (method: string, path: string) =>
  calls.filter((call) => call.method === method && call.path === path)

describe('MasterListsPage', () => {
  it('lists every crop with its names, category, unit and an Inactive badge', async () => {
    renderPage()

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Master lists' }),
    ).toBeInTheDocument()
    // The name in the screen language, and again in the line with all three names
    expect(await screen.findAllByText('Beans')).toHaveLength(2)
    expect(screen.getByText('බෝංචි')).toBeInTheDocument()
    expect(screen.getAllByText('No Tamil name yet')).toHaveLength(2)
    expect(await screen.findByText('Default unit: Kilogram')).toBeInTheDocument()
    expect(screen.getByText('Inactive')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Activate: Okra' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Deactivate: Beans' })).toBeInTheDocument()
  })

  it('adds a crop and loads the list again', async () => {
    const user = userEvent.setup()
    answers[`POST ${BASE}/crops`] = () => json(201, { ...beans, id: 7, nameEn: 'Leeks' })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Add a crop' }))
    const form = screen.getByRole('form', { name: 'Add a crop' })
    await user.type(within(form).getByLabelText('English name'), '  Leeks ')
    await user.type(within(form).getByLabelText('Sinhala name'), 'ලීක්ස්')
    await user.selectOptions(within(form).getByLabelText('Category'), 'VEGETABLE')
    await within(form).findByRole('option', { name: 'Kilogram' })
    await user.selectOptions(within(form).getByLabelText('Default unit'), '5')
    await user.click(within(form).getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(sent('POST', `${BASE}/crops`)).toHaveLength(1))
    expect(sent('POST', `${BASE}/crops`)[0].body).toEqual({
      nameEn: 'Leeks',
      nameSi: 'ලීක්ස්',
      category: 'VEGETABLE',
      defaultUnitId: 5,
    })
    await waitFor(() => expect(screen.queryByRole('form')).not.toBeInTheDocument())
    expect(sent('GET', `${BASE}/crops`).length).toBeGreaterThan(1)
  })

  it('says what to fix and sends nothing when required fields are empty', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Add a crop' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Enter the English name.')).toBeInTheDocument()
    expect(screen.getByText('Enter the Sinhala name.')).toBeInTheDocument()
    expect(screen.getAllByText('Choose a category.').length).toBeGreaterThan(1)
    expect(sent('POST', `${BASE}/crops`)).toHaveLength(0)
  })

  it('shows a taken English name under the field', async () => {
    const user = userEvent.setup()
    answers[`PUT ${BASE}/crops/3`] = () =>
      json(409, {
        status: 409,
        code: 'CONFLICT',
        detail: 'A crop with this English name already exists.',
      })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Edit: Beans' }))
    const form = screen.getByRole('form', { name: 'Change Beans' })
    const english = within(form).getByLabelText('English name')
    expect(english).toHaveValue('Beans')
    await user.clear(english)
    await user.type(english, 'Okra')
    await user.click(within(form).getByRole('button', { name: 'Save' }))

    expect(
      await screen.findByText('A crop with this English name already exists. Use another name.'),
    ).toBeInTheDocument()
    expect(english).toHaveAttribute('aria-invalid', 'true')
  })

  it('deactivates and activates a crop', async () => {
    const user = userEvent.setup()
    answers[`POST ${BASE}/crops/3/deactivate`] = () => json(200, { ...beans, active: false })
    answers[`POST ${BASE}/crops/4/activate`] = () => json(200, { ...okra, active: true })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Deactivate: Beans' }))
    await user.click(screen.getByRole('button', { name: 'Activate: Okra' }))

    await waitFor(() => expect(sent('POST', `${BASE}/crops/4/activate`)).toHaveLength(1))
    expect(sent('POST', `${BASE}/crops/3/deactivate`)).toHaveLength(1)
  })

  it('tells the administrator when a deactivation fails', async () => {
    const user = userEvent.setup()
    answers[`POST ${BASE}/crops/3/deactivate`] = () => json(500, { code: 'INTERNAL_ERROR' })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Deactivate: Beans' }))

    expect(await screen.findByText('The change was not saved. Try again.')).toBeInTheDocument()
  })

  it('opens the varieties of a crop and adds one with only an English name', async () => {
    const user = userEvent.setup()
    answers[`POST ${BASE}/crops/3/varieties`] = () => json(201, { ...greenBeans, id: 10 })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Varieties: Beans' }))
    expect(await screen.findByRole('heading', { name: 'Varieties of Beans' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Edit: Green' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add a variety' }))
    const form = screen.getByRole('form', { name: 'Add a variety' })
    await user.type(within(form).getByLabelText('English name'), 'Yellow')
    await user.click(within(form).getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(sent('POST', `${BASE}/crops/3/varieties`)).toHaveLength(1))
    expect(sent('POST', `${BASE}/crops/3/varieties`)[0].body).toEqual({ nameEn: 'Yellow' })
  })

  it('renames a district but never offers to add one', async () => {
    const user = userEvent.setup()
    answers[`PUT ${BASE}/districts/1`] = () => json(200, colombo)
    renderPage('/master-lists?list=districts')

    expect(await screen.findByText('Western')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Districts' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.queryByRole('button', { name: /add/i })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Edit: Colombo' }))
    const form = screen.getByRole('form', { name: 'Change the names of Colombo' })
    await user.clear(within(form).getByLabelText('Sinhala name'))
    await user.type(within(form).getByLabelText('Sinhala name'), 'කොළඹ නගරය')
    await user.click(within(form).getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(sent('PUT', `${BASE}/districts/1`)).toHaveLength(1))
    expect(sent('PUT', `${BASE}/districts/1`)[0].body).toEqual({
      nameEn: 'Colombo',
      nameSi: 'කොළඹ නගරය',
      nameTa: 'கொழும்பு',
    })
  })

  it('shows the fixed code and kind of each unit', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Units' }))

    expect(await screen.findByText('Code: KG')).toBeInTheDocument()
    expect(screen.getByText('Weight')).toBeInTheDocument()
  })

  it('says how to recover when a list cannot be loaded', async () => {
    answers[`GET ${BASE}/crops`] = () => json(403, { status: 403, code: 'FORBIDDEN' })
    renderPage()

    expect(
      await screen.findByText('The list could not be loaded. Reload the page to try again.'),
    ).toBeInTheDocument()
  })
})
