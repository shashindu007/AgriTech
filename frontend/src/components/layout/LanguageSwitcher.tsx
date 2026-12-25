import { useTranslation } from 'react-i18next'
import { SUPPORTED_LANGUAGES, type Language } from '../../i18n/languages'
import { usePreferencesStore } from '../../stores/preferences'
import { Chip } from '../ui'
import styles from './LanguageSwitcher.module.css'

/**
 * Switches the website between Sinhala and English. Each language name is written in its
 * own language, so people can find theirs even if they cannot read the current one.
 * Goes in the header (AppLayout `headerEnd`). `onChoose` also hears each choice, for example to
 * save it on the account of a signed-in user (ATC-005).
 */
export function LanguageSwitcher({
  onChoose,
}: Readonly<{ onChoose?: (language: Language) => void }>) {
  const { t } = useTranslation()
  const language = usePreferencesStore((state) => state.language)
  const setLanguage = usePreferencesStore((state) => state.setLanguage)

  return (
    <div role="group" aria-label={t('language.label')} className={styles.switcher}>
      {SUPPORTED_LANGUAGES.map((code) => (
        <Chip
          key={code}
          lang={code}
          selected={code === language}
          onClick={() => {
            setLanguage(code)
            onChoose?.(code)
          }}
        >
          {t(`language.${code}`)}
        </Chip>
      ))}
    </div>
  )
}
