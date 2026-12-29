# Frontend rules

React + TypeScript + Vite, TanStack Query, Zustand, React Hook Form + Zod, react-i18next,
Leaflet + OpenStreetMap, Recharts. Built with npm (Node 24). Screen design rules are in [ui-design.md](ui-design.md).

## Folders

```
frontend/src/
  app/              App, router (role guards), providers, layout
  api/client.ts     adds the access token, renews it once, shows clear errors
  api/generated/    generated from OpenAPI, never edited by hand
  stores/           Zustand: session (short pass in memory only), preferences (language)
  features/         one folder per backend module, same name
    accounts/ farms/ crops/ finance/ weather/ guidance/
    prices/ marketplace/ inputshop/ notifications/ admin/
  components/       shared parts used by many features
    ui/             design-system components (see ui-design.md)
    form/           shared form fields
    layout/         app layout pieces, FocusBox for forms that open in a page
    map/            shared Leaflet map
    status/         shared notice for old data
    price/          shared price label: reference price, asking price, buyer offer
  lib/              small helpers (money, dates, units)
  i18n/locales/     en/ si/ ta/
  styles/tokens.css colours, shadows and sizes
  test/setup.ts     test setup for Vitest
```

Inside one feature:

```
features/marketplace/
  routes.ts       addresses of the pages, each with lazyPage()
  pages/          ListingSearchPage.tsx, CompareOffersPage.tsx, ...
  components/     ListingForm.tsx, OfferTable.tsx, ...
  hooks/          React hooks used only by this feature
  api/            queries.ts (read), mutations.ts (change)
  schemas/        Zod form rules
  __tests__/
  index.ts        what this feature exports
```

- A feature may import from `components/`, `api/`, `stores/`, `lib/` and its own folder only.
  Never import from inside another feature.
- A new page opens with `lazyPage()` (`lib/lazyPage.ts`), so it is downloaded when somebody opens it. Never import a
  page in `index.ts` or `routes.ts`. A form or map behind a button uses `LazyPart`
  (`components/status`). CI stops a first download that is too big: [performance.md](../performance.md).

## Data
- Server data goes through TanStack Query (loading, errors, caching).
- When a reload fails, keep the data and open forms and add `OldDataNotice`. The full error is only for a page without
  data. See [outside-services.md](../outside-services.md).
- Zustand keeps only browser state: who is signed in, the short-lived access token and the chosen language.
- The access token lives in memory only. Never in `localStorage` or `sessionStorage`.
- Use the generated API types. Never write API types by hand.

## Forms
- React Hook Form + Zod. One schema gives both the checks and the error messages.
- Every field has a visible label. Error messages say how to fix the problem.

## Languages
- All visible text lives in the i18n files. No hard-coded text in components.
- Sinhala (`si`) and English (`en`) in Release 1. Every key also exists in `ta`; until Tamil text is
  ready, English is shown with a "Not yet available in Tamil" label.
- The language is saved on the account (`PUT /api/accounts/me/language`, ATC-005). After signing in,
  the website switches to it; a choice in the language switch is saved again. Signed out, the choice
  stays on the phone only (`stores/preferences`). A Tamil user sees English with
  `TamilFallbackNote`.
- Untranslated text is never shown as translated.
- Dates, numbers and units look the same in every language. Money is shown as Rs.

## Maps and charts
- Leaflet + OpenStreetMap with the OpenStreetMap attribution visible.
- Never show an exact farm or plot location to other users; use the district and a rounded point.
- Recharts only when enough real data exists. Never invent missing periods.

## Phone first and accessibility
- Design for the phone first. No sideways scrolling.
- Everything works with a keyboard. Contrast meets the design system. The rules and the automatic check
  for a new page are in [accessibility.md](../accessibility.md).

## Tests
- Vitest + React Testing Library for components and screens.
- Playwright for whole journeys (two users at once for list -> offer -> accept).
- Before pushing: `npm run lint`, `npm run typecheck`, `npm test`.
