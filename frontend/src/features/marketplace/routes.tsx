import type { RouteObject } from 'react-router'
import { CompareOffersPage } from './pages/CompareOffersPage'
import { ListingDetailPage } from './pages/ListingDetailPage'
import { MarketplaceTermsPage } from './pages/MarketplaceTermsPage'
import { MarketPage } from './pages/MarketPage'
import { MyListingsPage } from './pages/MyListingsPage'

/** Pages of the marketplace feature, placed under /market by app/router.tsx. */
export const marketplaceRoutes: RouteObject[] = [
  { index: true, element: <MarketPage /> },
  // The server lets only farmers in; the role guard on the route comes with ATC-009
  { path: 'listings', element: <MyListingsPage /> },
  { path: 'listings/:id', element: <ListingDetailPage /> },
  // Also only for farmers
  { path: 'listings/:id/offers', element: <CompareOffersPage /> },
  { path: 'terms', element: <MarketplaceTermsPage /> },
]
