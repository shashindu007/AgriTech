import { describe, expect, it } from 'vitest'
import { ApiError } from '../../../api/client'
import type { FarmFormOptions } from '../api/queries'
import {
  districtName,
  formatNumber,
  messageKey,
  saveProblem,
  unitName,
} from '../components/farmText'

const lists: FarmFormOptions = {
  districts: [{ id: 4, nameEn: 'Kandy', nameSi: 'මහනුවර' }],
  areaUnits: [{ code: 'ACRE', nameEn: 'Acre', nameSi: 'අක්කර' }],
}

function apiError(status: number, code?: string, body?: unknown): ApiError {
  return new ApiError(status, 'x', code, body)
}

describe('farm names', () => {
  it('uses the Sinhala name only on the Sinhala screen', () => {
    expect(districtName(lists, 4, 'si')).toBe('මහනුවර')
    expect(districtName(lists, 4, 'en')).toBe('Kandy')
    expect(unitName(lists, 'ACRE', 'si')).toBe('අක්කර')
  })

  it('shows nothing for an unknown district and the code for an unknown unit', () => {
    expect(districtName(lists, 99, 'en')).toBe('')
    expect(districtName(undefined, 4, 'en')).toBe('')
    expect(unitName(lists, 'HECTARE', 'en')).toBe('HECTARE')
    expect(unitName(undefined, undefined, 'en')).toBe('')
  })
})

describe('formatNumber', () => {
  it('groups thousands and keeps up to 3 decimals', () => {
    expect(formatNumber(10117.15)).toBe('10,117.15')
    expect(formatNumber(0.1234)).toBe('0.123')
    expect(formatNumber(undefined)).toBe('0')
  })
})

describe('saveProblem', () => {
  it('lists the fields the server refused', () => {
    const error = apiError(400, 'VALIDATION_FAILED', {
      errors: [{ field: 'name' }, {}, { field: 'village' }],
    })
    expect(saveProblem(error)).toEqual({ kind: 'fields', fields: ['name', 'village'] })
  })

  it('handles a validation error without a body', () => {
    expect(saveProblem(apiError(400, 'VALIDATION_FAILED', null))).toEqual({
      kind: 'fields',
      fields: [],
    })
  })

  it('knows a taken name, a missing record and anything else', () => {
    expect(saveProblem(apiError(409))).toEqual({ kind: 'nameTaken' })
    expect(saveProblem(apiError(404))).toEqual({ kind: 'message', key: 'notFound' })
    expect(saveProblem(apiError(500))).toEqual({ kind: 'message', key: 'saveFailed' })
    expect(saveProblem(new Error('offline'))).toEqual({ kind: 'message', key: 'saveFailed' })
  })

  it('gives one message key for a failure without a form field', () => {
    expect(messageKey(apiError(404))).toBe('notFound')
    expect(messageKey(apiError(409))).toBe('saveFailed')
  })
})
