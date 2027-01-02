import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** The dealer's own products (ATC-078); app/router.tsx lets only dealers in. */
export const productRoutes: RouteObject[] = [
  {
    path: 'my-products',
    lazy: lazyPage(() => import('./pages/MyProductsPage'), 'MyProductsPage'),
  },
]

/** The dealer's own pages (ATC-077); app/router.tsx lets only dealers in. */
export const dealerRoutes: RouteObject[] = [
  { path: 'shop', lazy: lazyPage(() => import('./pages/MyShopPage'), 'MyShopPage') },
]

/** Shops as farmers see them; for every signed-in user. */
export const shopRoutes: RouteObject[] = [
  { path: 'shops/:dealerId', lazy: lazyPage(() => import('./pages/ShopPage'), 'ShopPage') },
]

/** The search of farm supplies (ATC-080); app/router.tsx lets farmers and administrators in. */
export const supplyRoutes: RouteObject[] = [
  { path: 'supplies', lazy: lazyPage(() => import('./pages/SuppliesPage'), 'SuppliesPage') },
]
