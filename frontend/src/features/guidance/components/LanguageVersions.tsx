import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { Button, Card, Tile } from '../../../components/ui'
import { useTranslateGuidanceArticle } from '../api/mutations'
import type { AdminGuidanceArticle, GuidanceLanguage } from '../api/queries'
import type { TranslationValues } from '../schemas/guidanceArticleSchemas'
import { ActionError } from './ActionError'
import { ArticleStatusBadge } from './ArticleStatusBadge'
import { TranslationForm } from './TranslationForm'
import { currentVersion, missingLanguages } from './versionRules'
import styles from './AdminGuidance.module.css'

/**
 * The language versions of an article (ATC-046): each with its status and a link, and a button
 * to add the Sinhala or English one when it is missing. A new version is a draft, so it opens
 * to be checked and sent for review.
 */
export function LanguageVersions({
  id,
  article,
}: Readonly<{ id: number; article: AdminGuidanceArticle }>) {
  const { t } = useTranslation('guidance')
  const navigate = useNavigate()
  const translate = useTranslateGuidanceArticle(id)
  const [language, setLanguage] = useState<GuidanceLanguage>()
  const missing = missingLanguages(article)
  // Another admin may have added the language while this one was typing
  const taken = language && currentVersion(article, language)

  const save = async (values: TranslationValues) => {
    if (language) {
      const version = await translate.mutateAsync({ language, ...values })
      await navigate(`../${version.id}`, { relative: 'path' })
    }
  }

  const close = () => {
    translate.reset()
    setLanguage(undefined)
  }

  return (
    <Card title={t('admin.versions.title')}>
      <div className={styles.actions}>
        <ul className={styles.list} aria-label={t('admin.versions.title')}>
          {article.versions?.map((version) => {
            const name = version.language && t(`admin.language.${version.language}`)
            return (
              <li key={version.id}>
                <Tile>
                  {version.id === id ? (
                    <span className={styles.rowTitle}>
                      {t('admin.versions.thisOne', { language: name })}
                    </span>
                  ) : (
                    <Link to={`../${version.id}`} relative="path" className={styles.versionLink}>
                      {name}
                    </Link>
                  )}
                  {version.status && <ArticleStatusBadge status={version.status} />}
                </Tile>
              </li>
            )
          })}
        </ul>

        {language ? (
          <>
            <ActionError
              error={translate.error}
              conflict={taken && { reason: 'languageTaken', version: taken }}
            />
            <TranslationForm
              key={language}
              article={article}
              language={language}
              pending={translate.isPending}
              onSave={save}
              onCancel={close}
            />
          </>
        ) : (
          missing.map((value) => (
            <Button key={value} variant="secondary" withIcon onClick={() => setLanguage(value)}>
              {t('admin.versions.add', { language: t(`admin.language.${value}`) })}
            </Button>
          ))
        )}
      </div>
    </Card>
  )
}
