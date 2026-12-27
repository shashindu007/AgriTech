import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Button, Input } from '../../../components/ui'
import styles from './ListingSearchForm.module.css'

/** The server refuses a longer text */
export const MAX_SEARCH = 100

type ListingSearchFormProps = {
  /** The text of the results on screen */
  text: string
  onSearch: (text: string) => void
}

/** Finds listings by crop or variety, on Enter or with the button. */
export function ListingSearchForm({ text, onSearch }: Readonly<ListingSearchFormProps>) {
  const { t } = useTranslation('admin')
  const [typed, setTyped] = useState(text)
  const [shownText, setShownText] = useState(text)

  // Another text in the address, for example after the back button. The form stays, so the focus
  // is not lost.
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
        label={t('moderation.listings.search')}
        value={typed}
        onChange={(event) => setTyped(event.target.value)}
        className={styles.field}
      />
      <Button type="submit">{t('moderation.listings.searchButton')}</Button>
    </form>
  )
}
