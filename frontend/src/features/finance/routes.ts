import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/**
 * Pages of the finance feature (ATC-026, ATC-027), placed under /farm by app/router.tsx. Only farmers may
 * open them (ATC-009).
 */
export const financeRoutes: RouteObject[] = [
  { path: 'costs', lazy: lazyPage(() => import('./pages/CropCostsPage'), 'CropCostsPage') },
  { path: 'income', lazy: lazyPage(() => import('./pages/IncomePage'), 'IncomePage') },
]
