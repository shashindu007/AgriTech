import type { RouteObject } from 'react-router'
import { MarketplaceTermsPage } from './pages/MarketplaceTermsPage'
import { MyListingsPage } from './pages/MyListingsPage'

/** Pages of the marketplace feature, placed under /market by app/router.tsx. */
export const marketplaceRoutes: RouteObject[] = [
  // The server lets only farmers in; the role guard on the route comes with ATC-009
  { path: 'listings', element: <MyListingsPage /> },
  { path: 'terms', element: <MarketplaceTermsPage /> },
]
