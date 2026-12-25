import { describe, expect, it } from 'vitest'
import i18n from '../i18n'
import { DEFAULT_LANGUAGE } from '../i18n/languages'
import { createPreferencesStore, PREFERENCES_STORAGE_KEY, usePreferencesStore } from './preferences'

describe('preferences store', () => {
  it('starts in Sinhala on the first visit', () => {
    expect(DEFAULT_LANGUAGE).toBe('si')
    expect(createPreferencesStore().getState().language).toBe('si')
  })

  it('switches the text and the page language', () => {
    usePreferencesStore.getState().setLanguage('si')

    expect(usePreferencesStore.getState().language).toBe('si')
    expect(i18n.language).toBe('si')
    expect(i18n.t('nav.home')).toBe('මුල් පිටුව')
    expect(document.documentElement.lang).toBe('si')
  })

  it('remembers the choice after a reload', () => {
    usePreferencesStore.getState().setLanguage('en')
    usePreferencesStore.getState().setLanguage('si')

    expect(JSON.parse(localStorage.getItem(PREFERENCES_STORAGE_KEY) ?? '{}')).toEqual({
      state: { language: 'si', areaUnit: '' },
      version: 0,
    })
    expect(createPreferencesStore().getState().language).toBe('si')
  })

  it('remembers the unit for land areas', () => {
    usePreferencesStore.getState().setAreaUnit('PERCH')

    expect(createPreferencesStore().getState().areaUnit).toBe('PERCH')
    usePreferencesStore.getState().setAreaUnit('')
  })

  it('ignores a saved unit that is not text', () => {
    localStorage.setItem(
      PREFERENCES_STORAGE_KEY,
      JSON.stringify({ state: { language: 'en', areaUnit: 5 }, version: 0 }),
    )

    expect(createPreferencesStore().getState()).toMatchObject({ language: 'en', areaUnit: '' })
  })

  it('saves only the language and the unit', () => {
    usePreferencesStore.getState().setLanguage('si')

    const saved = JSON.parse(localStorage.getItem(PREFERENCES_STORAGE_KEY) ?? '{}')
    expect(Object.keys(saved.state)).toEqual(['language', 'areaUnit'])
  })

  it.each([
    ['a language we do not offer', JSON.stringify({ state: { language: 'fr' }, version: 0 })],
    ['Tamil, which is not offered yet', JSON.stringify({ state: { language: 'ta' }, version: 0 })],
    ['broken JSON', '{not json'],
  ])('falls back to the default for %s', (_case, saved) => {
    localStorage.setItem(PREFERENCES_STORAGE_KEY, saved)

    expect(createPreferencesStore().getState().language).toBe(DEFAULT_LANGUAGE)
  })
})
