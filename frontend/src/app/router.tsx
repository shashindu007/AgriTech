import type { RouteObject } from 'react-router'
import { accountsRoutes, ownAccountRoutes } from '../features/accounts'
import { adminRoutes } from '../features/admin'
import { cropsRoutes } from '../features/crops'
import { farmsRoutes } from '../features/farms'
import { financeRoutes } from '../features/finance'
import {
  adminAnnouncementRoutes,
  adminGuidanceRoutes,
  announcementRoutes,
  guidanceRoutes,
  officerGuidanceRoutes,
} from '../features/guidance'
import {
  dealerRoutes,
  productRoutes,
  shopRoutes,
  supplyOrderRoutes,
  supplyRoutes,
} from '../features/inputshop'
import {
  buyerRoutes,
  marketplaceRoutes,
  marketplaceTermsRoutes,
  orderRoutes,
  sellerRoutes,
} from '../features/marketplace'
import { notificationsRoutes, unsubscribeRoutes } from '../features/notifications'
import { adminPricesRoutes, priceAlertRoutes, pricesRoutes } from '../features/prices'
import { adminWeatherRoutes, CropAlerts, TaskWeather, weatherRoutes } from '../features/weather'
import {
  ADMIN_ROLES,
  BUY_ROLES,
  FARM_ROLES,
  GUIDANCE_ROLES,
  MARKET_ROLES,
  OFFICER_ROLES,
  ORDER_ROLES,
  PRICE_ROLES,
  SELL_ROLES,
  SHOP_ROLES,
  SUPPLY_ROLES,
  WEATHER_ROLES,
} from './navigation'
import { FirstPageLoading } from './PageLoading'
import { ErrorPage } from './pages/ErrorPage'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { RequireRole } from './RequireRole'
import { RootLayout } from './RootLayout'

/**
 * All pages of the website. Each feature replaces its placeholder with its own routes
 * (features/<name>/routes.ts, docs/rules/frontend.md).
 * RequireRole says who may open which page (ATC-009). A new page goes inside the right one.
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
        hydrateFallbackElement: <FirstPageLoading />,
        children: [
          { index: true, element: <HomePage /> },
          {
            element: <RequireRole roles={FARM_ROLES} />,
            children: [
              {
                path: 'farm',
                children: [
                  ...farmsRoutes,
                  ...cropsRoutes(<CropAlerts />, TaskWeather),
                  ...financeRoutes,
                ],
              },
            ],
          },
          {
            path: 'market',
            children: [
              { element: <RequireRole roles={MARKET_ROLES} />, children: marketplaceRoutes },
              { element: <RequireRole roles={SELL_ROLES} />, children: sellerRoutes },
              { element: <RequireRole roles={BUY_ROLES} />, children: buyerRoutes },
              { element: <RequireRole roles={ORDER_ROLES} />, children: orderRoutes },
              ...marketplaceTermsRoutes,
            ],
          },
          {
            path: 'prices',
            children: [
              { element: <RequireRole roles={PRICE_ROLES} />, children: pricesRoutes },
              { element: <RequireRole roles={FARM_ROLES} />, children: priceAlertRoutes },
            ],
          },
          {
            element: <RequireRole roles={WEATHER_ROLES} />,
            children: [{ path: 'weather', children: weatherRoutes }],
          },
          {
            element: <RequireRole roles={GUIDANCE_ROLES} />,
            children: [{ path: 'guidance', children: guidanceRoutes }],
          },
          {
            element: <RequireRole roles={SHOP_ROLES} />,
            children: [...dealerRoutes, ...productRoutes],
          },
          { element: <RequireRole roles={SUPPLY_ROLES} />, children: supplyRoutes },
          { element: <RequireRole roles={FARM_ROLES} />, children: supplyOrderRoutes },
          {
            element: <RequireRole roles={OFFICER_ROLES} />,
            children: [{ path: 'guidance/mine', children: officerGuidanceRoutes }],
          },
          {
            path: 'admin',
            element: <RequireRole roles={ADMIN_ROLES} />,
            children: [
              ...adminRoutes,
              { path: 'prices', children: adminPricesRoutes },
              { path: 'weather', children: adminWeatherRoutes },
              { path: 'guidance', children: adminGuidanceRoutes },
              { path: 'announcements', children: adminAnnouncementRoutes },
            ],
          },
          ...accountsRoutes,
          ...unsubscribeRoutes,
          {
            // Announcements (ATC-095) and shops (ATC-077) are for every signed-in user
            element: <RequireRole />,
            children: [
              ...ownAccountRoutes,
              ...notificationsRoutes,
              ...shopRoutes,
              { path: 'announcements', children: announcementRoutes },
            ],
          },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
]
