# Website hosting (Cloudflare Pages)

Owner: Gayash. The website is hosted on Cloudflare Pages (free plan).

| Address                                            | Built from                           |
| -------------------------------------------------- | ------------------------------------ |
| https://agritech-connect.pages.dev                 | `main` (every merge)                 |
| `https://<branch-name>.agritech-connect.pages.dev` | every pushed branch (preview per PR) |

Build settings: root `frontend`, command `npm run build`, output `dist`, variable `NODE_VERSION=24`.
Ask Gayash for access to the Cloudflare account. Never share a login in chat.

## `/api` forwarding

`functions/api/[[path]].ts` forwards every `/api/*` request to the backend, so the website and
the API share one address (needed for the HttpOnly refresh cookie). In development, Vite does the same
(see `vite.config.ts`).

- Set `API_ORIGIN` (for example `https://api.example.org`) in Cloudflare:
  project → Settings → Variables and secrets. It is an address, not a secret.
- Until `API_ORIGIN` is set (no server yet, see ADR-008), `/api/*` answers `503` in our error format.

## Test it on your laptop

```bash
npm run build
npx wrangler pages dev dist
```

Open http://localhost:8788 (website) and http://localhost:8788/api/farms/plots (503 JSON).
To forward to a local backend, add `--binding API_ORIGIN=http://localhost:8080`.

## Known follow-up

The generated API types (`src/api/generated/`) are not committed. When code starts to import them,
the Cloudflare build must generate them first, or the build will fail.
