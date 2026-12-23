import type { RouteObject } from 'react-router'
import { ProfilePage } from './pages/ProfilePage'
import { RegisterPage } from './pages/RegisterPage'
import { SignInPage } from './pages/SignInPage'

/** Sign-up, sign-in and profile pages (ATC-001, ATC-002), placed at the top level by app/router.tsx. */
export const accountsRoutes: RouteObject[] = [
  { path: 'register', element: <RegisterPage /> },
  { path: 'sign-in', element: <SignInPage /> },
  { path: 'profile', element: <ProfilePage /> },
]
