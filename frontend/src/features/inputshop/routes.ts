import type { RouteObject } from 'react-router'
import { lazyPage } from '../../lib/lazyPage'

/** The dealer's own products (ATC-078); app/router.tsx lets only dealers in. */
export const productRoutes: RouteObject[] = [
  {
    path: 'my-products',
    lazy: lazyPage(() => import('./pages/MyProductsPage'), 'MyProductsPage'),
  },
]
