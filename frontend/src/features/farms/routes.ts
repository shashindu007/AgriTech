import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/**
 * Pages of the farms feature (ATC-010), placed under /farm by app/router.tsx. Only farmers may open them (ATC-009).
 */
export const farmsRoutes: RouteObject[] = [
  { index: true, lazy: lazyPage(() => import('./pages/MyFarmPage'), 'MyFarmPage') },
]
