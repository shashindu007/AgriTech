import type { RouteObject } from 'react-router'
import { accountsRoutes } from '../features/accounts'
import { adminRoutes } from '../features/admin'
import { adminGuidanceRoutes, guidanceRoutes } from '../features/guidance'
import { marketplaceRoutes } from '../features/marketplace'
import { adminPricesRoutes, pricesRoutes } from '../features/prices'
import { pageTitles } from './navigation'
import { ErrorPage } from './pages/ErrorPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PlaceholderPage } from './pages/PlaceholderPage'
import { RootLayout } from './RootLayout'

/**
 * All pages of the website. Each feature replaces its placeholder with its own routes
 * (features/<name>/routes.tsx, docs/rules/frontend.md).
 * Role guards (who may open which page) are added with the sign-in work (ATC-009).
 */
export const routes: RouteObject[] = [
  {
    element: <RootLayout />,
    // The layout itself crashed: show the error page alone
    errorElement: <ErrorPage />,
    children: [
      {
        // A page crashed: show the error page inside the layout, so the menu still works
        errorElement: <ErrorPage />,
        children: [
          { index: true, element: <PlaceholderPage title={pageTitles.home} /> },
          { path: 'farm', element: <PlaceholderPage title={pageTitles.farm} /> },
          {
            path: 'market',
            children: [
              { index: true, element: <PlaceholderPage title={pageTitles.market} /> },
              ...marketplaceRoutes,
            ],
          },
          { path: 'prices', children: pricesRoutes },
          { path: 'admin/prices', children: adminPricesRoutes },
          { path: 'guidance', children: guidanceRoutes },
          { path: 'admin/guidance', children: adminGuidanceRoutes },
          ...accountsRoutes,
          { path: 'profile', element: <PlaceholderPage title={pageTitles.profile} /> },
          { path: 'admin', children: adminRoutes },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
]
