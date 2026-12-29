import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Input, Textarea } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import type { AdminGuidanceArticle, GuidanceLanguage } from '../api/queries'
import {
  LIMITS,
  translationSchema,
  type GuidanceErrorKey,
  type TranslationValues,
} from '../schemas/guidanceArticleSchemas'
import { invalidFields } from './serverErrors'
import { stepsOf } from './steps'
import styles from './AdminGuidance.module.css'

type TranslationFormProps = {
  /** The article to translate. Its tags and source are copied by the server. */
  article: AdminGuidanceArticle
  language: GuidanceLanguage
  pending: boolean
  onSave: (values: TranslationValues) => Promise<unknown>
  onCancel: () => void
}

/**
 * The title and steps of an article in another language (ATC-046), with the original text next
 * to it (above it on a phone).
 */
export function TranslationForm({
  article,
  language,
  pending,
  onSave,
  onCancel,
}: Readonly<TranslationFormProps>) {
  const { t } = useTranslation('guidance')
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<TranslationValues>({
    resolver: zodResolver(translationSchema),
    defaultValues: { title: '', body: '' },
  })
  const name = t(`admin.language.${language}`)

  const submit = handleSubmit(async (values) => {
    try {
      await onSave(values)
    } catch (error) {
      const refused = invalidFields(error)
      markRefusedFields(
        { setError, getFieldState },
        (['title', 'body'] as const).filter((field) => refused.includes(field)),
        'serverInvalid',
      )
      // Other failures are shown above the form (ActionError); the typed text stays
    }
  })

  const field = (key: keyof TranslationValues) => {
    const message = errors[key]?.message
    return {
      error: message ? t(`admin.errors.${message as GuidanceErrorKey}`) : undefined,
      lang: language.toLowerCase(),
      ...register(key),
    }
  }

  return (
    <div className={styles.translation}>
      <section className={styles.original} aria-label={t('admin.versions.original')}>
        <p className={styles.meta}>{t('admin.versions.original')}</p>
        <div className={styles.original} lang={article.language?.toLowerCase()}>
          <p className={styles.rowTitle}>{article.title}</p>
          <ol className={styles.steps}>
            {stepsOf(article.body).map((line, index) => (
              // Steps have no ID of their own; their place in the list is what they are
              <li key={index}>{line}</li>
            ))}
          </ol>
        </div>
      </section>
      <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
        <p className={styles.note}>{t('admin.versions.note')}</p>
        <Input
          label={t('admin.versions.titleField', { language: name })}
          maxLength={LIMITS.title}
          autoComplete="off"
          {...field('title')}
        />
        <Textarea
          label={t('admin.versions.bodyField', { language: name })}
          hint={t('admin.field.bodyHint')}
          rows={10}
          maxLength={LIMITS.body}
          {...field('body')}
        />
        <div className={styles.badges}>
          <Button type="submit" disabled={pending} withIcon>
            {t('admin.action.saveDraft')}
          </Button>
          <Button variant="secondary" disabled={pending} onClick={onCancel}>
            {t('admin.versions.cancel')}
          </Button>
        </div>
      </form>
    </div>
  )
}
