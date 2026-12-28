import { useState } from 'react'
import { Button, Input } from '../ui'
import styles from './SearchForm.module.css'

type SearchFormProps = {
  label: string
  hint?: string
  button: string
  /** The server refuses a longer text */
  maxLength: number
  /** The text of the results on screen */
  text: string
  onSearch: (text: string) => void
}

/** A search box that searches on Enter or with the button (ATC-057, ATC-093). */
export function SearchForm({
  label,
  hint,
  button,
  maxLength,
  text,
  onSearch,
}: Readonly<SearchFormProps>) {
  const [typed, setTyped] = useState(text)
  const [shownText, setShownText] = useState(text)

  // Another text in the address, for example after the back button: put it in the box. The form
  // itself stays, so the focus is not lost.
  if (text !== shownText) {
    setShownText(text)
    setTyped(text)
  }

  return (
    <form
      role="search"
      className={hint ? styles.form : `${styles.form} ${styles.noHint}`}
      onSubmit={(event) => {
        event.preventDefault()
        onSearch(typed.trim())
      }}
    >
      <Input
        type="search"
        enterKeyHint="search"
        maxLength={maxLength}
        label={label}
        hint={hint}
        value={typed}
        onChange={(event) => setTyped(event.target.value)}
        className={styles.field}
      />
      <Button type="submit">{button}</Button>
    </form>
  )
}
