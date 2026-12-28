import axe from 'axe-core'

/**
 * Looks for accessibility mistakes in what is on the test screen (ATC-102): fields and buttons
 * without a name, wrong ARIA, headings that skip a level. Answers with one line for each mistake,
 * so a failing test says what to fix: `expect(await accessibilityProblems()).toEqual([])`.
 *
 * jsdom draws nothing, so colours are checked in components/ui/designTokens.test.ts instead.
 */
export async function accessibilityProblems(screen: Element = document.body): Promise<string[]> {
  const { violations } = await axe.run(screen, {
    runOnly: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'best-practice'],
    rules: {
      'color-contrast': { enabled: false },
      // A test often shows one part without the layout, which has the landmarks and the h1
      region: { enabled: false },
      'page-has-heading-one': { enabled: false },
      'landmark-one-main': { enabled: false },
    },
    resultTypes: ['violations'],
  })
  return violations.flatMap(({ id, help, nodes }) =>
    nodes.map((node) => `${id}: ${help} in ${node.html}`),
  )
}
