import { Link, type RouteObject } from 'react-router'
import { accountsRoutes } from '../features/accounts'
import { adminRoutes } from '../features/admin'
import { cropsRoutes } from '../features/crops'
import { farmsRoutes } from '../features/farms'
import {
  adminAnnouncementRoutes,
  adminGuidanceRoutes,
  announcementRoutes,
  guidanceRoutes,
} from '../features/guidance'
import { marketplaceRoutes } from '../features/marketplace'
import { adminPricesRoutes, pricesRoutes } from '../features/prices'
import { adminWeatherRoutes, CropAlerts, weatherRoutes } from '../features/weather'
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
          {
            index: true,
            element: (
              <PlaceholderPage
                title={pageTitles.home}
                // The phone menu has no place for Weather, so phones open it from here until
                // the real Home page with its weather card exists
                action={
                  <>
                    <p>
                      <Link to="/weather">{pageTitles.openWeather}</Link>
                    </p>
                    <p>
                      <Link to="/announcements">{pageTitles.openAnnouncements}</Link>
                    </p>
                  </>
                }
              />
            ),
          },
          { path: 'farm', children: [...farmsRoutes, ...cropsRoutes(<CropAlerts />)] },
          { path: 'market', children: marketplaceRoutes },
          { path: 'prices', children: pricesRoutes },
          { path: 'admin/prices', children: adminPricesRoutes },
          { path: 'weather', children: weatherRoutes },
          { path: 'admin/weather', children: adminWeatherRoutes },
          { path: 'guidance', children: guidanceRoutes },
          { path: 'admin/guidance', children: adminGuidanceRoutes },
          { path: 'announcements', children: announcementRoutes },
          { path: 'admin/announcements', children: adminAnnouncementRoutes },
          ...accountsRoutes,
          { path: 'profile', element: <PlaceholderPage title={pageTitles.profile} /> },
          { path: 'admin', children: adminRoutes },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
]
