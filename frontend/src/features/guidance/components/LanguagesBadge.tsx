import { Fragment } from 'react'
import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'
import type { GuidanceLanguage } from '../api/queries'

/** The same order everywhere, whatever order the server sends */
const ORDER = ['SI', 'EN', 'TA'] as const satisfies readonly GuidanceLanguage[]

/**
 * Every language an article is published in (ATC-046), as "සිංහල · English". Each name is in its
 * own language, as in the language switch, so farmers can find theirs.
 */
export function LanguagesBadge({
  languages,
}: Readonly<{ languages: GuidanceLanguage[] | undefined }>) {
  const { t } = useTranslation('guidance')
  const shown = ORDER.filter((language) => languages?.includes(language))
  if (shown.length === 0) {
    return null
  }
  return (
    <Badge>
      {shown.map((language, index) => (
        <Fragment key={language}>
          {index > 0 && ' · '}
          <span lang={language.toLowerCase()}>{t(`languageName.${language}`)}</span>
        </Fragment>
      ))}
    </Badge>
  )
}
