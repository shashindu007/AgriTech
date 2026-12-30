import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** The dealer's own products (ATC-078); app/router.tsx lets only dealers in. */
export const productRoutes: RouteObject[] = [
  {
    path: 'my-products',
    lazy: lazyPage(() => import('./pages/MyProductsPage'), 'MyProductsPage'),
  },
]

/** The dealer's own pages (ATC-077), and the orders they received (ATC-083); app/router.tsx lets only dealers in. */
export const dealerRoutes: RouteObject[] = [
  { path: 'shop', lazy: lazyPage(() => import('./pages/MyShopPage'), 'MyShopPage') },
  {
    path: 'shop/orders',
    lazy: lazyPage(() => import('./pages/ReceivedOrdersPage'), 'ReceivedOrdersPage'),
  },
  {
    path: 'shop/orders/:id',
    lazy: lazyPage(() => import('./pages/ReceivedOrderPage'), 'ReceivedOrderPage'),
  },
]

/** Shops as farmers see them; for every signed-in user. */
export const shopRoutes: RouteObject[] = [
  { path: 'shops/:dealerId', lazy: lazyPage(() => import('./pages/ShopPage'), 'ShopPage') },
]

/** The search of farm supplies (ATC-080) and one product (ATC-081); app/router.tsx lets farmers and administrators in. */
export const supplyRoutes: RouteObject[] = [
  { path: 'supplies', lazy: lazyPage(() => import('./pages/SuppliesPage'), 'SuppliesPage') },
  { path: 'supplies/:id', lazy: lazyPage(() => import('./pages/SupplyPage'), 'SupplyPage') },
]

/** What a farmer ordered or asked (ATC-082); app/router.tsx lets only farmers in. */
export const supplyOrderRoutes: RouteObject[] = [
  {
    path: 'supplies/orders',
    lazy: lazyPage(() => import('./pages/PlacedOrdersPage'), 'PlacedOrdersPage'),
  },
  {
    path: 'supplies/orders/:id',
    lazy: lazyPage(() => import('./pages/PlacedOrderPage'), 'PlacedOrderPage'),
  },
]
