// Cloudflare Pages Function: forwards every /api/* request to the backend server,
// so the website and the API share one address (needed for the HttpOnly refresh cookie).
// In development, Vite's proxy does the same job (see vite.config.ts).

// Settings for this function. API_ORIGIN is set in the Cloudflare dashboard,
// for example https://api.example.org. It is an address, not a secret.
interface Env {
  API_ORIGIN?: string
}

// The small part of Cloudflare's "context" object that we use.
interface PagesContext {
  request: Request
  env: Env
}

export async function onRequest({ request, env }: PagesContext): Promise<Response> {
  if (!env.API_ORIGIN) {
    // No server yet (see ADR-008): answer in our normal error format instead of crashing.
    return Response.json(
      {
        status: 503,
        title: 'Service unavailable',
        detail: 'The server is not available yet. Please try again later.',
        code: 'INTERNAL_ERROR',
      },
      { status: 503, headers: { 'Content-Type': 'application/problem+json' } },
    )
  }

  // Keep the same path and query, only change the server address.
  // /api/farms/plots?page=2 -> https://<API_ORIGIN>/api/farms/plots?page=2
  const incoming = new URL(request.url)
  const target = new URL(incoming.pathname + incoming.search, env.API_ORIGIN)

  // Copy the method, headers (including cookies) and body of the original request.
  const forwarded = new Request(target, request)
  // The visitor's address, for the limit on sign-in attempts (ATC-002). Always overwritten, so a
  // visitor cannot choose it.
  forwarded.headers.set('X-Client-Ip', request.headers.get('CF-Connecting-IP') ?? '')
  // redirect: 'manual' passes any redirect back to the browser instead of following it here.
  return fetch(forwarded, { redirect: 'manual' })
}
