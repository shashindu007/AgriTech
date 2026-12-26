import type { RouteObject } from 'react-router'
import { CropCostsPage } from './pages/CropCostsPage'
import { IncomePage } from './pages/IncomePage'

/**
 * Pages of the finance feature (ATC-026, ATC-027), placed under /farm by app/router.tsx. Only farmers may
 * open them (ATC-009).
 */
export const financeRoutes: RouteObject[] = [
  { path: 'costs', element: <CropCostsPage /> },
  { path: 'income', element: <IncomePage /> },
]
