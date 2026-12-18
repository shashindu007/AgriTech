# Price labels (`components/price`)

Shared label that says which kind of price is shown (ATC-053). Users must never mix up these
three prices (Product Backlog, business rule 6):

| `kind`      | Label           | Where                        | Story            |
| ----------- | --------------- | ---------------------------- | ---------------- |
| `reference` | Reference price | Prices page, Home price card | ATC-047, ATC-053 |
| `asking`    | Asking price    | Produce listings             | ATC-055          |
| `offer`     | Buyer offer     | Offers on a listing          | ATC-063          |

## Use it

```tsx
import { PriceKindLabel } from '../../../components/price/PriceKindLabel'
```

```tsx
<PriceKindLabel kind="asking" />
```

Put the label next to the price, or in the title of the card that holds the prices.

## Rules

- Always use this label for these three prices. Do not write your own words for them.
- A reference price is never a real sale price. Do not show it as "live" or as a price someone
  will pay.
- The texts are in `i18n/locales/*/common.json` under `priceKind`.
