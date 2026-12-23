import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { usePreferencesStore } from '../../../stores/preferences'
import { CropCycleForm, type PlotChoice } from '../components/CropCycleForm'

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status })
}

const answers: Record<string, () => Response> = {
  '/api/crops/crops': () =>
    json(200, [
      { id: 3, nameEn: 'Beans', nameSi: 'බෝංචි', active: true },
      { id: 4, nameEn: 'Carrot', nameSi: 'කැරට්', active: true },
    ]),
  '/api/crops/crops/3/varieties': () =>
    json(200, [
      { id: 31, cropId: 3, nameEn: 'Test bean variety', active: true },
      { id: 32, cropId: 3, nameEn: 'Old bean variety', active: false },
    ]),
  '/api/crops/crops/4/varieties': () => json(200, []),
  '/api/shared/units': () =>
    json(200, [
      { id: 5, code: 'KG', kind: 'WEIGHT', nameEn: 'Kilogram' },
      { id: 1, code: 'ACRE', kind: 'AREA', nameEn: 'Acre' },
    ]),
}

const plots: PlotChoice[] = [{ id: 9, name: 'Test plot' }]

beforeEach(() => {
  vi.stubGlobal('fetch', async (path: string) => answers[String(path)]())
})

function renderForm(plotChoices: PlotChoice[] = plots) {
  const onSave = vi.fn()
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <CropCycleForm plots={plotChoices} onSave={onSave} />
    </QueryClientProvider>,
  )
  return onSave
}

const save = () => userEvent.click(screen.getByRole('button', { name: 'Save crop' }))

async function fillRequired() {
  await userEvent.selectOptions(screen.getByLabelText('Plot'), '9')
  await userEvent.selectOptions(
    screen.getByLabelText('Crop'),
    await screen.findByRole('option', { name: 'Beans' }),
  )
  await userEvent.type(screen.getByLabelText('Planting date'), '2026-12-01')
  await userEvent.type(screen.getByLabelText('Expected harvest date'), '2027-03-01')
}

describe('Plan a crop form (ATC-016)', () => {
  it('saves a crop with its variety, season and planned quantity', async () => {
    const onSave = renderForm()
    await fillRequired()
    await userEvent.selectOptions(
      screen.getByLabelText('Variety (optional)'),
      await screen.findByRole('option', { name: 'Test bean variety' }),
    )
    await userEvent.selectOptions(screen.getByLabelText('Season (optional)'), 'MAHA')
    await userEvent.type(screen.getByLabelText('Expected harvest (optional)'), '500')
    await userEvent.selectOptions(screen.getByLabelText('Unit'), 'Kilogram')
    await save()

    await waitFor(() => expect(onSave).toHaveBeenCalledOnce())
    expect(onSave.mock.calls[0][0]).toEqual({
      plotId: '9',
      cropId: '3',
      varietyId: '31',
      season: 'MAHA',
      plantingDate: '2026-12-01',
      expectedHarvestDate: '2027-03-01',
      plannedQuantity: '500',
      plannedUnitId: '5',
      notes: '',
    })
  })

  it('offers only active varieties, and only weight units for the planned quantity', async () => {
    renderForm()
    await userEvent.selectOptions(
      screen.getByLabelText('Crop'),
      await screen.findByRole('option', { name: 'Beans' }),
    )

    expect(await screen.findByRole('option', { name: 'Test bean variety' })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Old bean variety' })).not.toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Acre' })).not.toBeInTheDocument()
  })

  it('clears the variety when the crop changes', async () => {
    renderForm()
    await userEvent.selectOptions(
      screen.getByLabelText('Crop'),
      await screen.findByRole('option', { name: 'Beans' }),
    )
    await userEvent.selectOptions(
      screen.getByLabelText('Variety (optional)'),
      await screen.findByRole('option', { name: 'Test bean variety' }),
    )
    await userEvent.selectOptions(screen.getByLabelText('Crop'), 'Carrot')

    await waitFor(() => expect(screen.getByLabelText('Variety (optional)')).toHaveValue(''))
  })

  it('says what is missing', async () => {
    const onSave = renderForm()
    await screen.findByRole('option', { name: 'Beans' })
    await save()

    expect(await screen.findByText('Choose the plot.')).toBeInTheDocument()
    expect(screen.getByText('Choose the crop.')).toBeInTheDocument()
    expect(screen.getByText('Enter the planting date.')).toBeInTheDocument()
    expect(screen.getByText('Enter the expected harvest date.')).toBeInTheDocument()
    expect(onSave).not.toHaveBeenCalled()
  })

  it('refuses a harvest date before the planting date', async () => {
    const onSave = renderForm()
    await fillRequired()
    await userEvent.clear(screen.getByLabelText('Expected harvest date'))
    await userEvent.type(screen.getByLabelText('Expected harvest date'), '2026-11-01')
    await save()

    expect(
      await screen.findByText(
        'The harvest date cannot be before the planting date. Choose a later date.',
      ),
    ).toBeInTheDocument()
    expect(onSave).not.toHaveBeenCalled()
  })

  it('needs a unit for a planned quantity', async () => {
    const onSave = renderForm()
    await fillRequired()
    await userEvent.type(screen.getByLabelText('Expected harvest (optional)'), '500')
    await save()

    expect(await screen.findByText('Choose the unit.')).toBeInTheDocument()
    expect(onSave).not.toHaveBeenCalled()
  })

  it('explains the empty plot list until the farm is added', async () => {
    renderForm([])
    expect(screen.getByLabelText('Plot')).toBeDisabled()
    expect(screen.getByText('Your plots appear here once your farm is added.')).toBeInTheDocument()
    await screen.findByRole('option', { name: 'Beans' })
  })

  it('is shown in Sinhala', async () => {
    usePreferencesStore.setState({ language: 'si' })
    renderForm()

    expect(screen.getByLabelText('සිටුවන දිනය')).toBeInTheDocument()
    expect(await screen.findByRole('option', { name: 'බෝංචි' })).toBeInTheDocument()
  })
})
