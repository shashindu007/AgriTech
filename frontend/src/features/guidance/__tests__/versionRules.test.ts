import { describe, expect, it } from 'vitest'
import type { SaveGuidanceArticle } from '../api/mutations'
import type { AdminGuidanceArticle } from '../api/queries'
import { correctionNeedsCheck, draftConflict, missingLanguages } from '../components/versionRules'

// Made-up test text only, never real farming advice (docs/rules/README.md)
const english = { id: 1, language: 'EN', status: 'PUBLISHED' } as const
const sinhala = { id: 2, language: 'SI', status: 'PUBLISHED' } as const
const article: AdminGuidanceArticle = {
  id: 1,
  language: 'EN',
  status: 'PUBLISHED',
  articleType: 'GUIDE',
  topic: 'PLANTING',
  title: 'Test title',
  body: 'Test step.',
  districtIds: [4, 5],
  officerAdvised: false,
  versions: [english, sinhala],
}
const text = { title: 'Test title', body: 'Test step.' }
const officerTopics = ['PEST_DISEASE'] as const

describe('missingLanguages', () => {
  it('offers Sinhala or English when no current version has it', () => {
    expect(missingLanguages(article)).toEqual([])
    expect(missingLanguages({ ...article, versions: [english] })).toEqual(['SI'])
    expect(missingLanguages({ ...article, language: 'SI', versions: [sinhala] })).toEqual(['EN'])
  })

  it('lets a new version take the place of an archived one', () => {
    const versions = [english, { ...sinhala, status: 'ARCHIVED' as const }]
    expect(missingLanguages({ ...article, versions })).toEqual(['SI'])
  })

  it('offers nothing for an archived article', () => {
    expect(missingLanguages({ ...article, status: 'ARCHIVED', versions: [] })).toEqual([])
  })
})

describe('correctionNeedsCheck', () => {
  const pest = { ...text, topic: 'PEST_DISEASE', officerAdvised: false }

  it('needs none when it is not a safety article', () => {
    const next = { ...text, title: 'Changed', topic: 'PLANTING', officerAdvised: false }
    expect(correctionNeedsCheck({ ...article, language: 'SI' }, next, officerTopics)).toBe(false)
  })

  it('needs one for Sinhala safety words that changed or were never checked', () => {
    const checked: AdminGuidanceArticle = {
      ...article,
      language: 'SI',
      topic: 'PEST_DISEASE',
      safetyCheckedAt: '2026-12-02T03:00:00Z',
    }
    expect(correctionNeedsCheck(checked, pest, officerTopics)).toBe(false)
    expect(correctionNeedsCheck(checked, { ...pest, body: 'New.' }, officerTopics)).toBe(true)
    expect(correctionNeedsCheck({ ...checked, safetyCheckedAt: null }, pest, officerTopics)).toBe(
      true,
    )
  })

  it('needs one when new tags make the published Sinhala version a safety article', () => {
    expect(correctionNeedsCheck(article, pest, officerTopics)).toBe(true)
    // It already was one, so its words were checked before
    expect(correctionNeedsCheck({ ...article, officerAdvised: true }, pest, officerTopics)).toBe(
      false,
    )
    // Farmers do not see a draft; it is checked when it is published
    const versions = [english, { ...sinhala, status: 'DRAFT' as const }]
    expect(correctionNeedsCheck({ ...article, versions }, pest, officerTopics)).toBe(false)
  })
})

describe('draftConflict', () => {
  const draft: AdminGuidanceArticle = { ...article, status: 'DRAFT' }
  const same: SaveGuidanceArticle = {
    ...text,
    articleType: 'GUIDE',
    topic: 'PLANTING',
    language: 'EN',
    districtIds: [5, 4],
    officerAdvised: false,
  }

  it('names the version that already has the language', () => {
    expect(draftConflict(draft, { ...same, language: 'SI' })).toEqual({
      reason: 'languageTaken',
      version: sinhala,
    })
  })

  it('names the published version that shares the changed tags', () => {
    const conflict = { reason: 'tagsShared', version: sinhala }
    expect(draftConflict(draft, { ...same, cropId: 3 })).toEqual(conflict)
    expect(draftConflict(draft, { ...same, districtIds: [4] })).toEqual(conflict)
  })

  it('finds no reason when the tags are the same, or no other version is published', () => {
    expect(draftConflict(draft, { ...same, title: 'New title' })).toBeUndefined()
    const versions = [english, { ...sinhala, status: 'IN_REVIEW' as const }]
    expect(draftConflict({ ...draft, versions }, { ...same, cropId: 3 })).toBeUndefined()
  })
})
