// Guards the rule "Never write a hex code or rgba value in a component" (docs/rules/ui-design.md).
// Colours must come from tokens.css, for example var(--color-primary).
import tokensCss from '../../styles/tokens.css?raw'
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

// How well two colours can be told apart, from 1 (the same) to 21 (black on white), as WCAG 2.2
// counts it. People with weak eyesight, or a phone in the sun, need at least the numbers below.
describe('contrast (ATC-102)', () => {
  const token = (name: string) => {
    const colour = new RegExp(`--color-${name}: (#[0-9a-f]{6});`).exec(tokensCss)?.[1]
    if (!colour) throw new Error(`tokens.css has no colour ${name}`)
    return colour
  }
  const brightness = (colour: string) => {
    const [red = 0, green = 0, blue = 0] = [1, 3, 5].map((start) => {
      const part = parseInt(colour.slice(start, start + 2), 16) / 255
      return part <= 0.04045 ? part / 12.92 : ((part + 0.055) / 1.055) ** 2.4
    })
    return 0.2126 * red + 0.7152 * green + 0.0722 * blue
  }
  const contrast = (one: string, other: string) => {
    const [dark = 0, light = 0] = [brightness(token(one)), brightness(token(other))].sort(
      (a, b) => a - b,
    )
    return (light + 0.05) / (dark + 0.05)
  }

  it.each([
    ['text', 'surface'],
    ['text', 'ground'],
    ['text', 'primary-tint'],
    ['text-soft', 'surface'],
    ['text-soft', 'ground'],
    ['text-nav', 'surface'],
    ['text-nav', 'track'],
    ['text-muted', 'surface'],
    ['text-muted', 'ground'],
    ['text-muted', 'primary-tint'],
    ['primary', 'surface'],
    ['primary', 'ground'],
    ['primary', 'primary-tint'],
    ['surface', 'primary-dark'],
    ['error', 'surface'],
    ['error', 'ground'],
    ['error', 'error-tint'],
    ['alert-text', 'alert'],
    ['alert-text', 'ready'],
  ])('text in %s can be read on %s', (text, background) => {
    expect(contrast(text, background)).toBeGreaterThanOrEqual(4.5)
  })

  it.each([
    ['border-field', 'surface'],
    ['border-field', 'ground'],
    ['alert-icon', 'alert'],
  ])('%s can be seen on %s', (shape, background) => {
    expect(contrast(shape, background)).toBeGreaterThanOrEqual(3)
  })
})
