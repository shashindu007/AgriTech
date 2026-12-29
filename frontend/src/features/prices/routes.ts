import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** Pages of the prices feature, placed under /prices by app/router.tsx. */
export const pricesRoutes: RouteObject[] = [
  {
    index: true,
    lazy: lazyPage(() => import('./pages/ReferencePricesPage'), 'ReferencePricesPage'),
  },
]

/**
 * Admin pages of the prices feature (ATC-051), placed under /admin/prices by app/router.tsx.
 * Only administrators may open them (ATC-009).
 */
export const adminPricesRoutes: RouteObject[] = [
  { index: true, lazy: lazyPage(() => import('./pages/AdminPricesPage'), 'AdminPricesPage') },
]
