# AgriTech Connect - frontend

React + TypeScript + Vite, mobile first, Sinhala / English (the Tamil file is present and falls back to English).

```
src/
├── app/                 App shell: router, providers (TanStack Query, i18n), layout wiring
├── features/<module>/   One folder per backend module
│   ├── api/             TanStack Query hooks calling the backend (uses generated types)
│   ├── components/      Components used only by this feature
│   ├── hooks/           Feature-specific hooks
│   └── pages/           Route-level screens
├── components/          Shared UI used by many features
│   ├── ui/              buttons, inputs, tables, alerts, empty states
│   ├── form/            form fields with React Hook Form + Zod
│   ├── layout/          header, menu, mobile menu
│   └── map/             shared Leaflet + OpenStreetMap component
├── api/generated/       TypeScript types generated from the backend OpenAPI (do not edit by hand)
├── lib/                 API client, formatting (dates, numbers, units), helpers
├── i18n/locales/        en/, si/, ta/ translation JSON files
├── stores/              small client state (Zustand), e.g. the access token in memory
├── styles/              global styles and design tokens
└── test/                test setup and helpers
functions/api/           Cloudflare Pages Function: forwards /api/* to the server
```

Rules: a feature may import from `components/`, `lib/`, `api/` and its own folder. Do not import from another
feature's folder; move shared code to `components/` or `lib/` instead.

Empty folders contain a `.gitkeep` file so Git tracks them. Delete it when you add the first real file.

```bash
npm install
npm run dev     # http://localhost:5173
npm run build
```
