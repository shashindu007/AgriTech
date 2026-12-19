import { describe, expect, it } from 'vitest'
import { nameIn, sortByName } from './names'

const beans = { nameEn: 'Beans', nameSi: 'බෝංචි', nameTa: null }

describe('nameIn', () => {
  it('picks the name in the screen language', () => {
    expect(nameIn(beans, 'si')).toBe('බෝංචි')
    expect(nameIn(beans, 'en')).toBe('Beans')
  })

  it('falls back to English when the translation is empty', () => {
    expect(nameIn(beans, 'ta')).toBe('Beans')
    expect(nameIn({ nameEn: 'Okra', nameSi: '' }, 'si')).toBe('Okra')
  })

  it('gives an empty text for a missing row', () => {
    expect(nameIn(undefined, 'en')).toBe('')
  })
})

describe('sortByName', () => {
  it('sorts by the name in the screen language without changing the input', () => {
    const rows = [{ nameEn: 'Carrot' }, { nameEn: 'Beans' }]

    expect(sortByName(rows, 'en').map((row) => row.nameEn)).toEqual(['Beans', 'Carrot'])
    expect(rows[0].nameEn).toBe('Carrot')
  })
})
