import { describe, expect, it } from 'vitest'
import type { z } from 'zod'
import { activitySchema } from '../schemas/activitySchemas'
import { cropCycleSchema, emptyCropCycle, stageChangeSchema } from '../schemas/cropCycleSchemas'
import { expenseSchema } from '../schemas/expenseSchemas'
import { fertilizerSchema } from '../schemas/fertilizerSchemas'

/** The error key of each field that failed, for example { plotId: 'plotRequired' }. */
function errorsOf(result: z.ZodSafeParseResult<unknown>) {
  return Object.fromEntries(
    (result.error?.issues ?? []).map((issue) => [issue.path.join('.'), issue.message]),
  )
}

const cycle = {
  ...emptyCropCycle,
  plotId: '3',
  cropId: '7',
  plantingDate: '2026-12-01',
  expectedHarvestDate: '2027-03-01',
}

describe('Crop cycle form (ATC-016)', () => {
  it('accepts a cycle with plot, crop and dates only', () => {
    expect(cropCycleSchema.safeParse(cycle).success).toBe(true)
  })

  it('needs a plot, a crop and both dates', () => {
    expect(errorsOf(cropCycleSchema.safeParse(emptyCropCycle))).toEqual({
      plotId: 'plotRequired',
      cropId: 'cropRequired',
      plantingDate: 'plantingDateRequired',
      expectedHarvestDate: 'harvestDateRequired',
    })
  })

  it('refuses a harvest date before the planting date, and allows the same day', () => {
    const early = { ...cycle, expectedHarvestDate: '2026-11-30' }
    expect(errorsOf(cropCycleSchema.safeParse(early))).toEqual({
      expectedHarvestDate: 'harvestBeforePlanting',
    })
    const sameDay = { ...cycle, expectedHarvestDate: '2026-12-01' }
    expect(cropCycleSchema.safeParse(sameDay).success).toBe(true)
  })

  it('takes Yala, Maha or Other as the season', () => {
    for (const season of ['YALA', 'MAHA', 'OTHER'] as const) {
      expect(cropCycleSchema.safeParse({ ...cycle, season }).success).toBe(true)
    }
    expect(cropCycleSchema.safeParse({ ...cycle, season: 'WINTER' }).success).toBe(false)
  })

  it('needs a unit for a planned quantity', () => {
    const noUnit = { ...cycle, plannedQuantity: '500' }
    expect(errorsOf(cropCycleSchema.safeParse(noUnit))).toEqual({ plannedUnitId: 'unitRequired' })
    expect(cropCycleSchema.safeParse({ ...noUnit, plannedUnitId: '1' }).success).toBe(true)
  })

  it.each(['0', '-5', 'abc', '1.2345', '1000000000'])(
    'refuses the planned quantity %s',
    (quantity) => {
      const result = cropCycleSchema.safeParse({
        ...cycle,
        plannedQuantity: quantity,
        plannedUnitId: '1',
      })
      expect(errorsOf(result)).toEqual({ plannedQuantity: 'quantityInvalid' })
    },
  )

  it('limits the notes', () => {
    const result = cropCycleSchema.safeParse({ ...cycle, notes: 'a'.repeat(2001) })
    expect(errorsOf(result)).toEqual({ notes: 'notesTooLong' })
  })
})

describe('Stage change (ATC-017)', () => {
  it('needs a stage', () => {
    expect(errorsOf(stageChangeSchema.safeParse({ stage: '' }))).toEqual({ stage: 'stageRequired' })
    expect(stageChangeSchema.safeParse({ stage: 'FLOWERING' }).success).toBe(true)
  })
})

describe('Farm activity (ATC-018)', () => {
  const activity = {
    activityType: 'WEEDING',
    activityDate: '2026-12-10',
    waterAmount: '',
    waterUnitId: '',
    notes: '',
  }

  it('accepts work with a date and no notes', () => {
    expect(activitySchema.safeParse(activity).success).toBe(true)
  })

  it('needs a type and a date', () => {
    const result = activitySchema.safeParse({ ...activity, activityType: '', activityDate: '' })
    expect(errorsOf(result)).toEqual({ activityType: 'typeRequired', activityDate: 'dateRequired' })
  })

  it('takes no date in the future', () => {
    const result = activitySchema.safeParse({ ...activity, activityDate: '2999-01-01' })
    expect(errorsOf(result)).toEqual({ activityDate: 'dateInFuture' })
  })

  it('takes a watering amount with its unit', () => {
    const watering = { ...activity, activityType: 'WATERING', waterAmount: '200' }
    expect(errorsOf(activitySchema.safeParse(watering))).toEqual({ waterUnitId: 'unitRequired' })
    expect(activitySchema.safeParse({ ...watering, waterUnitId: '4' }).success).toBe(true)
  })
})

describe('Fertilizer use (ATC-019)', () => {
  const fertilizer = {
    productName: 'Test fertilizer',
    quantity: '25',
    unitId: '1',
    applicationDate: '2026-12-10',
    costLkr: '',
  }

  it('accepts a record without a cost', () => {
    expect(fertilizerSchema.safeParse(fertilizer).success).toBe(true)
  })

  it('needs the type, amount, unit and date', () => {
    const result = fertilizerSchema.safeParse({
      productName: ' ',
      quantity: '',
      unitId: '',
      applicationDate: '',
      costLkr: '',
    })
    expect(errorsOf(result)).toEqual({
      productName: 'productRequired',
      quantity: 'quantityRequired',
      unitId: 'unitRequired',
      applicationDate: 'dateRequired',
    })
  })

  it.each(['0', '-1', 'ten'])('refuses the amount %s', (quantity) => {
    expect(errorsOf(fertilizerSchema.safeParse({ ...fertilizer, quantity }))).toEqual({
      quantity: 'quantityInvalid',
    })
  })

  it('takes no date in the future', () => {
    const result = fertilizerSchema.safeParse({ ...fertilizer, applicationDate: '2999-01-01' })
    expect(errorsOf(result)).toEqual({ applicationDate: 'dateInFuture' })
  })

  it('takes a cost in rupees and cents only', () => {
    expect(fertilizerSchema.safeParse({ ...fertilizer, costLkr: '1500.50' }).success).toBe(true)
    expect(errorsOf(fertilizerSchema.safeParse({ ...fertilizer, costLkr: '10.005' }))).toEqual({
      costLkr: 'amountInvalid',
    })
  })
})

describe('Expense (ATC-020)', () => {
  const expense = {
    category: 'LABOUR',
    expenseDate: '2026-12-10',
    amountLkr: '3000',
    description: '',
  }

  it('accepts a cost with category, date and amount', () => {
    expect(expenseSchema.safeParse(expense).success).toBe(true)
  })

  it('needs a category, a date and an amount', () => {
    const result = expenseSchema.safeParse({
      category: '',
      expenseDate: '',
      amountLkr: '',
      description: '',
    })
    expect(errorsOf(result)).toEqual({
      category: 'categoryRequired',
      expenseDate: 'dateRequired',
      amountLkr: 'amountRequired',
    })
  })

  it.each(['0', '-100', '1.234'])('refuses the amount %s', (amountLkr) => {
    expect(errorsOf(expenseSchema.safeParse({ ...expense, amountLkr }))).toEqual({
      amountLkr: 'amountInvalid',
    })
  })
})
