import { useState } from 'react'
import type { CropCycle } from '../api/queries'

/**
 * The crops that were growing when this page showed them and are finished now (ATC-025). They
 * leave the list, so the page tells where they went. Also when another phone finished one.
 * @param cycles undefined while loading
 */
export function useJustFinished(cycles: readonly CropCycle[] | undefined): CropCycle[] {
  const [seen, setSeen] = useState<readonly (number | undefined)[]>([])
  const all = cycles ?? []
  const fresh = all.filter((cycle) => cycle.status === 'ACTIVE' && !seen.includes(cycle.id))
  if (fresh.length > 0) setSeen([...seen, ...fresh.map((cycle) => cycle.id)])
  return all.filter((cycle) => cycle.status !== 'ACTIVE' && seen.includes(cycle.id))
}
