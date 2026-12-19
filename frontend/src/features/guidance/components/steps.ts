/**
 * The text of an article split into steps: one step per non-empty line. Farmers (ATC-039) and
 * reviewers (ATC-042) see the same steps.
 */
export function stepsOf(body: string | null | undefined): string[] {
  return (body ?? '')
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
}
