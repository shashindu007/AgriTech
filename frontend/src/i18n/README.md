# Translations (react-i18next)

Rules: [docs/rules/frontend.md](../../../docs/rules/frontend.md#languages). All visible text lives
in these files, never in a component.

## Files

```
i18n/
  locales/en/common.json   English (source: the types come from here)
  locales/si/common.json   Sinhala
  locales/ta/common.json   Tamil: same keys, English text until Tamil is ready
  resources.ts             lists every file (bundled, no loading step)
  languages.ts             languages, default language (si)
  index.ts                 i18next setup, follows the preferences store
```

## Use a text

```tsx
const { t } = useTranslation() // common.json
const { t } = useTranslation('marketplace') // a feature's own file
t('nav.home')
```

Keys are typed: a key missing from the English file is a TypeScript error.

## Add a text

1. Add the key to `en`, `si` and `ta` (`ta` gets the English text for now).
   Key format: `<feature>:<page>.<item>`, for example `marketplace:compare.acceptButton`.
2. A Sinhala-speaking teammate checks the Sinhala text in the pull request.
3. `npm test` fails if a key is missing from one language or an `en`/`si` text is empty.

## Add a feature namespace

1. Create `locales/{en,si,ta}/<feature>.json`.
2. Add it to `resources.ts` (all three languages) and to `resources` in `i18next.d.ts`.

## Change the language

Call `usePreferencesStore.getState().setLanguage('si')` (or use `<LanguageSwitcher />`).
The store remembers the choice in this browser; `index.ts` switches the text and `<html lang>`.

## Tamil

Every key exists in `ta`, but Tamil is not in the language switch yet. When it is added, show
English text with a "Not yet available in Tamil" label until a text is translated. Never show
untranslated text as if it were translated.
