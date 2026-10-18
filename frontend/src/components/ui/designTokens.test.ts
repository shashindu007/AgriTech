// Guards the rule "Never write a hex code or rgba value in a component" (docs/rules/ui-design.md).
// Colours must come from tokens.css, for example var(--color-primary).
import { describe, expect, it } from 'vitest'

const files = import.meta.glob<string>(['./*.module.css', './*.tsx', '!./*.test.tsx'], {
  query: '?raw',
  import: 'default',
  eager: true,
})

const rawColour = /#[0-9a-f]{3,8}\b|\b(?:rgba?|hsla?)\(/i

describe('design tokens', () => {
  it('finds the component files', () => {
    expect(Object.keys(files).length).toBeGreaterThan(10)
  })

  it.each(Object.entries(files))('%s uses only colours from tokens.css', (_path, source) => {
    expect(source).not.toMatch(rawColour)
  })
})
