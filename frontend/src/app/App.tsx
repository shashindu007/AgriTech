import { createBrowserRouter, RouterProvider } from 'react-router'
import { routes } from './router'

const router = createBrowserRouter(routes)

/** The website: every address in the browser shows its page inside the app layout. */
export function App() {
  return <RouterProvider router={router} />
}
