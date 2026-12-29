import { useState } from 'react'
import type { VersionConflict } from '../components/versionRules'

/** What worked last, shown as a green message until the next step. */
export type ArticleStep =
  'saved' | 'submitted' | 'published' | 'sentBack' | 'corrected' | 'archived'

/** The result of the last step on an article page: what worked, or why it failed. */
export function useArticleSteps() {
  const [done, setDone] = useState<ArticleStep>()
  const [error, setError] = useState<Error | null>(null)
  const [conflict, setConflict] = useState<VersionConflict>()

  /**
   * Runs one step: clears the last message, then shows what worked or why it failed.
   * "reason" is the language version that a refusal (409) would be about, if any.
   */
  const run = async (
    step: () => Promise<unknown>,
    success: ArticleStep,
    reason?: VersionConflict,
  ) => {
    setDone(undefined)
    setError(null)
    setConflict(reason)
    try {
      await step()
      setDone(success)
    } catch (failure) {
      setError(failure as Error)
      throw failure
    }
  }

  return { run, done, error, conflict }
}
