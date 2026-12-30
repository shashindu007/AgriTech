# UI design rules: "Paddy Green, Rounded" (agreed 15 Oct 2026)

## Colours and tokens
- Use only the CSS variables in `frontend/src/styles/tokens.css`, for example `var(--color-primary)`.
- Never write a hex code or rgba value in a component or screen file.
- If a colour is missing, ask the team. Do not add a new one on your own.

## Shapes
- Page background: `--color-ground` on phone and PC.
- Cards:
  - background `--color-surface`, 1px `--color-border`;
  - radius `--radius-card` (28px on PC, 24px on phone);
  - no heavy shadow.
- Rows inside cards are tiles, not lines: `--color-ground` fill, radius `--radius-tile`.
- Buttons are full pills (`--radius-pill`), height 56 on PC and 54 on phone.
  Main actions have an icon circle: an arrow on primary, a plus on secondary.
- Chips and badges are full pills. Filter chips are 40px tall on PC and 36px on phone.
  The selected chip is filled primary.
- Header: a floating white pill with `--shadow-header`. The active nav item is a filled primary pill.
- Phone menu: a floating pill bar at the bottom with 5 items (Home, Farm, Market, Prices, Profile),
  with `--shadow-nav`. On a narrow phone the active item is less round (`--radius-tile`), so a long word fits.
- Inputs are not pills: radius `--radius-input` (16), height at least 52, 1.5px `--color-border-field`.
  On error, the border and message use `--color-error`.
- Anything you can tap is at least 44 × 44 px.

## Type
- Font: Figtree, with Noto Sans Sinhala for Sinhala text.
- Headings use weight 800 with tight letter spacing.
- Sizes (PC / phone):
  - page title 46 / 30
  - section 24 / 20
  - card title 22 / 20
  - body 16 / 16
  - caption 14 / 14 (bigger since ATC-102: 12 was too small to read on a phone)
  - phone menu 14, and 12 on a phone narrower than 430px

## Status colours
- Price change chips always show ▲, ▼ or =. Never rely on colour alone.
  - up: `--color-primary` on `--color-primary-tint`
  - down: `--color-error` on `--color-error-tint`
  - same: `--color-text-nav` on `--color-track`
- Warnings use `--color-alert` with `--color-alert-text`. Never use red alone.
- "Ready to harvest": `--color-ready` badge, `--color-harvest` bar, `--color-ready-border` card border.

## Components
- Shared components live in `frontend/src/components/ui/`:
  Button, Chip, Badge, Card, Tile, Input, Select, Alert, ProgressBar, DayRing, PageHeader, AppLayout, BottomNav.
- Feature screens import these. They never restyle them or make their own copies.
- If a screen needs a new part, add it to `components/ui/` in its own small pull request first.
