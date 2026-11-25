import type { RouteObject } from 'react-router'
import { ReferencePricesPage } from './pages/ReferencePricesPage'

/** Pages of the prices feature, placed under /prices by app/router.tsx. */
export const pricesRoutes: RouteObject[] = [{ index: true, element: <ReferencePricesPage /> }]
