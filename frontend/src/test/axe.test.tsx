import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { accessibilityProblems } from './axe'

// If the checker stopped working, every accessibility test would pass without a word
describe('accessibilityProblems', () => {
  it('finds a field without a label and a heading that skips a level', async () => {
    render(
      <>
        <h1>Page</h1>
        <h3>Card</h3>
        <input />
      </>,
    )

    const problems = await accessibilityProblems()

    expect(problems).toHaveLength(2)
    expect(problems).toContainEqual(expect.stringMatching(/^heading-order: .*<h3>/))
    expect(problems).toContainEqual(expect.stringMatching(/^label: .*<input>/))
  })

  it('finds nothing wrong on a correct screen', async () => {
    render(
      <label>
        Village <input />
      </label>,
    )

    expect(await accessibilityProblems()).toEqual([])
  })
})
