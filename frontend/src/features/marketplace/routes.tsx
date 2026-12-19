import type { RouteObject } from 'react-router'
import { MarketplaceTermsPage } from './pages/MarketplaceTermsPage'

/** Pages of the marketplace feature, placed under /market by app/router.tsx. */
export const marketplaceRoutes: RouteObject[] = [
  { path: 'terms', element: <MarketplaceTermsPage /> },
]
