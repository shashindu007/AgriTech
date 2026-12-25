import { useEffect } from 'react'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { refreshAccessToken } from '../api/client'
import { routes } from './router'

const router = createBrowserRouter(routes)

/** The website: every address in the browser shows its page inside the app layout. */
export function App() {
  // The access token is only in memory, so after a reload the refresh cookie signs in again
  useEffect(() => {
    void refreshAccessToken()
  }, [])

  return <RouterProvider router={router} />
}
