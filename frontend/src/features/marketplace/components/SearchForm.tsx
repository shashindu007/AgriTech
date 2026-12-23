import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button, Input } from '../../../components/ui'
import styles from './SearchForm.module.css'

/** The longest text the server accepts */
export const MAX_SEARCH = 100

type SearchFormProps = {
  /** The text of the results on screen */
  text: string
  onSearch: (text: string) => void
}

/** The search box of the Market page (ATC-057). It searches on Enter or with the button. */
export function SearchForm({ text, onSearch }: Readonly<SearchFormProps>) {
  const { t } = useTranslation('marketplace')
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
      className={styles.form}
      onSubmit={(event) => {
        event.preventDefault()
        onSearch(typed.trim())
      }}
    >
      <Input
        type="search"
        enterKeyHint="search"
        maxLength={MAX_SEARCH}
        label={t('search.label')}
        hint={t('search.hint')}
        value={typed}
        onChange={(event) => setTyped(event.target.value)}
        className={styles.field}
      />
      <Button type="submit">{t('search.button')}</Button>
    </form>
  )
}
