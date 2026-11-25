import type { RouteObject } from 'react-router'
import { pricesRoutes } from '../features/prices'
import { pageTitles } from './navigation'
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
    children: [
      { index: true, element: <PlaceholderPage title={pageTitles.home} /> },
      { path: 'farm', element: <PlaceholderPage title={pageTitles.farm} /> },
      { path: 'market', element: <PlaceholderPage title={pageTitles.market} /> },
      { path: 'prices', children: pricesRoutes },
      { path: 'guidance', element: <PlaceholderPage title={pageTitles.guidance} /> },
      { path: 'profile', element: <PlaceholderPage title={pageTitles.profile} /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
