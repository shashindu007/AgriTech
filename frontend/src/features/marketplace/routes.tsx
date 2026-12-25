import type { RouteObject } from 'react-router'
import { MarketplaceTermsPage } from './pages/MarketplaceTermsPage'
import { MarketPage } from './pages/MarketPage'
import { MyListingsPage } from './pages/MyListingsPage'

// Pages of the marketplace feature, placed under /market by app/router.tsx, which also says who may
// open them (ATC-009).

/** For everyone who may see what is for sale */
export const marketplaceRoutes: RouteObject[] = [{ index: true, element: <MarketPage /> }]

/** For farmers, who sell */
export const sellerRoutes: RouteObject[] = [{ path: 'listings', element: <MyListingsPage /> }]

/** Open to everyone, also before signing up */
export const marketplaceTermsRoutes: RouteObject[] = [
  { path: 'terms', element: <MarketplaceTermsPage /> },
]
