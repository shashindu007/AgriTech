import { describe, expect, it } from 'vitest'
import type { z } from 'zod'
import { emptyHarvest, expectedHarvestSchema, harvestSchema } from '../schemas/harvestSchemas'

/** The error key of each field that failed, for example { quantity: 'quantityRequired' }. */
function errorsOf(result: z.ZodSafeParseResult<unknown>) {
  return Object.fromEntries(
    (result.error?.issues ?? []).map((issue) => [issue.path.join('.'), issue.message]),
  )
}

describe('Expected harvest (ATC-021)', () => {
  it('may be left empty', () => {
    expect(
      expectedHarvestSchema.safeParse({ plannedQuantity: '', plannedUnitId: '' }).success,
    ).toBe(true)
  })

  it('needs a unit for the quantity', () => {
    const noUnit = { plannedQuantity: '800', plannedUnitId: '' }
    expect(errorsOf(expectedHarvestSchema.safeParse(noUnit))).toEqual({
      plannedUnitId: 'unitRequired',
    })
    expect(expectedHarvestSchema.safeParse({ ...noUnit, plannedUnitId: '5' }).success).toBe(true)
  })

  it('refuses a quantity that is not above 0', () => {
    const zero = { plannedQuantity: '0', plannedUnitId: '5' }
    expect(errorsOf(expectedHarvestSchema.safeParse(zero))).toEqual({
      plannedQuantity: 'quantityInvalid',
    })
  })
})

describe('Actual harvest (ATC-022)', () => {
  const schema = harvestSchema({ plantingDate: '2026-09-01', today: '2026-12-21' })
  const harvest = { ...emptyHarvest, harvestDate: '2026-12-20', quantity: '450', unitId: '5' }

  it('accepts a harvest without grade, loss or notes', () => {
    expect(schema.safeParse(harvest).success).toBe(true)
  })

  it('needs the date, quantity and unit', () => {
    expect(errorsOf(schema.safeParse(emptyHarvest))).toEqual({
      harvestDate: 'dateRequired',
      quantity: 'quantityRequired',
      unitId: 'unitRequired',
    })
  })

  it('takes a date from planting until today only', () => {
    expect(errorsOf(schema.safeParse({ ...harvest, harvestDate: '2026-08-31' }))).toEqual({
      harvestDate: 'harvestBeforePlanting',
    })
    expect(errorsOf(schema.safeParse({ ...harvest, harvestDate: '2026-12-22' }))).toEqual({
      harvestDate: 'harvestDateFuture',
    })
    expect(schema.safeParse({ ...harvest, harvestDate: '2026-09-01' }).success).toBe(true)
    expect(schema.safeParse({ ...harvest, harvestDate: '2026-12-21' }).success).toBe(true)
  })

  it('takes a loss up to the whole harvest, with a reason', () => {
    const withLoss = { ...harvest, lossQuantity: '450', lossReason: 'Test rain damage' }
    expect(schema.safeParse(withLoss).success).toBe(true)
  })

  it('refuses a loss bigger than the harvest', () => {
    expect(errorsOf(schema.safeParse({ ...harvest, lossQuantity: '450.5' }))).toEqual({
      lossQuantity: 'lossTooBig',
    })
  })

  it.each(['0', '-3', 'some'])('refuses the loss %s', (lossQuantity) => {
    expect(errorsOf(schema.safeParse({ ...harvest, lossQuantity }))).toEqual({
      lossQuantity: 'quantityInvalid',
    })
  })

  it('limits the loss reason', () => {
    const result = schema.safeParse({ ...harvest, lossReason: 'a'.repeat(201) })
    expect(errorsOf(result)).toEqual({ lossReason: 'lossReasonTooLong' })
  })
})
