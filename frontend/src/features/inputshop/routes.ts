import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** The dealer's own pages (ATC-077); app/router.tsx lets only dealers in. */
export const dealerRoutes: RouteObject[] = [
  { path: 'shop', lazy: lazyPage(() => import('./pages/MyShopPage'), 'MyShopPage') },
]

/** Shops as farmers see them; for every signed-in user. */
export const shopRoutes: RouteObject[] = [
  { path: 'shops/:dealerId', lazy: lazyPage(() => import('./pages/ShopPage'), 'ShopPage') },
]
