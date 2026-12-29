import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

// Pages of the marketplace feature, placed under /market by app/router.tsx, which also says who may
// open them (ATC-009).

/** For everyone who may see what is for sale */
export const marketplaceRoutes: RouteObject[] = [
  { index: true, lazy: lazyPage(() => import('./pages/MarketPage'), 'MarketPage') },
  {
    path: 'listings/:id',
    lazy: lazyPage(() => import('./pages/ListingDetailPage'), 'ListingDetailPage'),
  },
]

/** For farmers, who sell */
export const sellerRoutes: RouteObject[] = [
  { path: 'listings', lazy: lazyPage(() => import('./pages/MyListingsPage'), 'MyListingsPage') },
  {
    path: 'listings/:id/offers',
    lazy: lazyPage(() => import('./pages/CompareOffersPage'), 'CompareOffersPage'),
  },
]

/** For buyers, who make offers (ATC-073) */
export const buyerRoutes: RouteObject[] = [
  { path: 'offers', lazy: lazyPage(() => import('./pages/MyOffersPage'), 'MyOffersPage') },
]

/** For farmers and buyers: the server shows everybody only their own orders */
export const orderRoutes: RouteObject[] = [
  { path: 'orders', lazy: lazyPage(() => import('./pages/MyOrdersPage'), 'MyOrdersPage') },
  { path: 'orders/:id', lazy: lazyPage(() => import('./pages/OrderPage'), 'OrderPage') },
]

/** Open to everyone, also before signing up */
export const marketplaceTermsRoutes: RouteObject[] = [
  {
    path: 'terms',
    lazy: lazyPage(() => import('./pages/MarketplaceTermsPage'), 'MarketplaceTermsPage'),
  },
]
