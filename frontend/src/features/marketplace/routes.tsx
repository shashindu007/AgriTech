import type { RouteObject } from 'react-router'
import { CompareOffersPage } from './pages/CompareOffersPage'
import { ListingDetailPage } from './pages/ListingDetailPage'
import { MarketplaceTermsPage } from './pages/MarketplaceTermsPage'
import { MarketPage } from './pages/MarketPage'
import { MyListingsPage } from './pages/MyListingsPage'
import { MyOffersPage } from './pages/MyOffersPage'

// Pages of the marketplace feature, placed under /market by app/router.tsx, which also says who may
// open them (ATC-009).

/** For everyone who may see what is for sale */
export const marketplaceRoutes: RouteObject[] = [
  { index: true, element: <MarketPage /> },
  { path: 'listings/:id', element: <ListingDetailPage /> },
]

/** For farmers, who sell */
export const sellerRoutes: RouteObject[] = [
  { path: 'listings', element: <MyListingsPage /> },
  { path: 'listings/:id/offers', element: <CompareOffersPage /> },
]

/** For buyers, who make offers (ATC-073) */
export const buyerRoutes: RouteObject[] = [{ path: 'offers', element: <MyOffersPage /> }]

/** Open to everyone, also before signing up */
export const marketplaceTermsRoutes: RouteObject[] = [
  { path: 'terms', element: <MarketplaceTermsPage /> },
]
