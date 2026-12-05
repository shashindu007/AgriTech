import type { RouteObject } from 'react-router'
import { AdminPricesPage } from './pages/AdminPricesPage'
import { ReferencePricesPage } from './pages/ReferencePricesPage'

/** Pages of the prices feature, placed under /prices by app/router.tsx. */
export const pricesRoutes: RouteObject[] = [{ index: true, element: <ReferencePricesPage /> }]

/**
 * Admin pages of the prices feature (ATC-051), placed under /admin/prices by app/router.tsx.
 * The server lets only administrators in; the role guard on the route comes with ATC-009.
 */
export const adminPricesRoutes: RouteObject[] = [{ index: true, element: <AdminPricesPage /> }]
