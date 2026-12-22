import { describe, expect, it } from 'vitest'
import type { z } from 'zod'
import { emptyHarvest, harvestSchema } from '../schemas/harvestSchemas'

/** The error key of each field that failed, for example { quantity: 'quantityRequired' }. */
function errorsOf(result: z.ZodSafeParseResult<unknown>) {
  return Object.fromEntries(
    (result.error?.issues ?? []).map((issue) => [issue.path.join('.'), issue.message]),
  )
}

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

  it('takes only whole numbers for units that are counted', () => {
    const counted = harvestSchema({
      plantingDate: '2026-09-01',
      today: '2026-12-21',
      countUnits: ['9'],
    })
    const pieces = { ...harvest, unitId: '9', quantity: '40', lossQuantity: '2' }
    expect(counted.safeParse(pieces).success).toBe(true)
    expect(
      errorsOf(counted.safeParse({ ...pieces, quantity: '40.5', lossQuantity: '1.5' })),
    ).toEqual({ quantity: 'wholeNumber', lossQuantity: 'wholeNumber' })
    expect(counted.safeParse({ ...harvest, quantity: '40.5' }).success).toBe(true)
  })

  it('limits the loss reason', () => {
    const result = schema.safeParse({ ...harvest, lossReason: 'a'.repeat(201) })
    expect(errorsOf(result)).toEqual({ lossReason: 'lossReasonTooLong' })
  })
})
