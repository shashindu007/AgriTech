# Accessibility (ATC-102)

People use the app with weak eyesight, in bright sun, with a keyboard only, with a screen reader, or for the
first time. Most of what they need is in the shared parts, so a new screen gets it for free when it uses them.

## Rules

**Text and colours**
- Use `--text-body` (16px) and `--text-caption` (14px). Never make text smaller. Only the words in
  the phone menu are 12px on a phone narrower than 400px (`--text-menu`): five Sinhala words do not fit otherwise.
- Text has a contrast of at least 4.5 with its background. The border of a field has at least 3, from
  `--color-border-field`. `--color-border` is only for cards and lines.
- Never show something with a colour alone. Add a word or a sign.

**Headings**
- One `PageHeader` on each page. It is the `h1` and also names the browser tab.
- The title of a `Card` is an `h2`. When the card is below an `h2` of the page, use `headingLevel={3}`.
- Use `CardSubheading` for a heading inside a card. It takes the next level by itself.

**Keyboard**
- Use a real `button` or link. Never put `onClick` on a `div`.
- When another page opens, the focus moves to `<main>` (`app/useFocusOnPageChange.ts`). When a button opens
  or closes a form on the same page, put both in a `FocusBox` (`components/layout`): it takes the focus when the button
  is gone.

**Fields and errors**
- Every field has a visible label: `Input`, `Select`, `Textarea`. A group of checkboxes is a `fieldset` with a
  `legend`, and `aria-describedby` points to its hint and error.
- An error says how to fix the problem: "Enter an amount above 0", not "Invalid amount".
- When the server refuses a field, use `markRefusedFields` (`lib/refusedFields.ts`)
  with `setError` and `getFieldState` of the form. It shows the message and
  moves to the first wrong field.

**Movement**
- `index.css` turns animations off for people who ask for that on their phone or PC. In code, do not use
  `behavior: 'smooth'`; it ignores this.

## Automatic checks

They run with `npm test`, so also in CI.

- `accessibilityProblems()` (`test/axe.ts`) checks the screen of a test with [axe](https://github.com/dequelabs/axe-core).
  Add this to the test of a new page, after its data is shown:

  ```tsx
  expect(await accessibilityProblems()).toEqual([])
  ```

- `components/ui/designTokens.test.ts` checks the contrast of the colours in `tokens.css`. Add a pair there when
  you use a new one.

## Check by hand

Automatic checks find only a part of the problems. For a new screen, also do this:

1. Put the mouse away. Use only Tab, Shift+Tab, Enter, Space and the arrow keys. Can you do everything, and do
   you always see where you are?
2. Save the form with a mistake. Are you at the wrong field, and does the message help?
3. Look at the screen at 360 px, in English and in Sinhala.
4. Make the browser zoom 200 %. Can you still read and use everything?

## Still to do

- Try the main journeys once with a screen reader on a real phone (TalkBack or VoiceOver).
- Check colours in a real browser on the pages, for example with axe in the browser test.
