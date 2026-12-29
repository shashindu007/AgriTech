// Every language has exactly the same keys, so no screen ever shows a raw key.
// This is what enforces "every key also exists in ta" (docs/rules/frontend.md).
import { describe, expect, it } from 'vitest'
import en from './locales/en'
import si from './locales/si'
import ta from './locales/ta'

const resources = { en, si, ta }

type Tree = { [key: string]: string | Tree }

/** Every text in a file as [dotted key, text], for example ['nav.home', 'Home']. */
function entries(tree: Tree, prefix = ''): [string, string][] {
  return Object.entries(tree).flatMap(([key, value]) =>
    typeof value === 'string' ? [[prefix + key, value]] : entries(value, `${prefix}${key}.`),
  )
}

const keysOf = (tree: Tree) =>
  entries(tree)
    .map(([key]) => key)
    .sort()

describe('translation files', () => {
  const namespaces = Object.keys(resources.en) as (keyof typeof resources.en)[]

  it.each(namespaces)('%s has the same keys in si and ta as in en', (namespace) => {
    const english = keysOf(resources.en[namespace])

    expect(keysOf(resources.si[namespace])).toEqual(english)
    expect(keysOf(resources.ta[namespace])).toEqual(english)
  })

  it.each(namespaces)('%s has no empty text in en or si', (namespace) => {
    for (const language of ['en', 'si'] as const) {
      const empty = entries(resources[language][namespace]).filter(([, text]) => !text.trim())
      expect(empty, `${language}/${namespace}.json`).toEqual([])
    }
  })
})
