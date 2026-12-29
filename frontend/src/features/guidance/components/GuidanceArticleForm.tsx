import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useId, useMemo, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Input, Select, Textarea } from '../../../components/ui'
import type { components } from '../../../api/generated/schema'
import { markRefusedFields } from '../../../lib/refusedFields'
import type { AdminGuidanceArticle, GuidanceTopic } from '../api/queries'
import { STAGES, TOPICS } from '../hooks/useGuidanceFilters'
import {
  LIMITS,
  guidanceArticleSchema,
  type GuidanceArticleValues,
  type GuidanceErrorKey,
} from '../schemas/guidanceArticleSchemas'
import { guidanceToday } from './dates'
import { districtName } from './districts'
import { SafetyCheck } from './SafetyCheck'
import { asksForSafetyCheck, invalidFields } from './serverErrors'
import { correctionNeedsCheck } from './versionRules'
import styles from './AdminGuidance.module.css'

type GuidanceCrop = components['schemas']['GuidanceCrop']
type GuidanceDistrict = components['schemas']['GuidanceDistrict']

const ARTICLE_TYPES = ['GUIDE', 'ADVISORY'] as const
const LANGUAGES = ['SI', 'EN', 'TA'] as const

const FIELDS = [
  'articleType',
  'cropId',
  'cropStage',
  'topic',
  'language',
  'title',
  'body',
  'sourceName',
  'sourceUrl',
  'sourcePublishedOn',
  'districtIds',
  'officerAdvised',
  'reason',
  'safetyWordingChecked',
] as const satisfies readonly (keyof GuidanceArticleValues)[]

type FieldName = (typeof FIELDS)[number]

/**
 * create = a new draft; edit = a draft or an article in review; correct = published guidance,
 * which keeps its source and language and needs a reason.
 */
export type GuidanceFormMode = 'create' | 'edit' | 'correct'

type GuidanceArticleFormProps = {
  mode: GuidanceFormMode
  /** The saved article, when there is one */
  article?: AdminGuidanceArticle
  /** Crops a new choice can use; the article's own crop is added when it was deactivated */
  crops: GuidanceCrop[]
  /** All districts, to tag the areas the advice is for (ATC-043) */
  districts: GuidanceDistrict[]
  /** Topics that always tell farmers to contact an officer (ATC-044) */
  officerTopics: GuidanceTopic[]
  cropsUnavailable: boolean
  submitLabel: string
  pending: boolean
  /** Sends the form. A field the server does not accept is marked on the field itself. */
  onSave: (values: GuidanceArticleValues) => Promise<unknown>
  /** Told whether the form has text that is not saved yet */
  onUnsavedChange?: (unsaved: boolean) => void
}

function startValues(article: AdminGuidanceArticle | undefined): GuidanceArticleValues {
  return {
    articleType: article?.articleType ?? 'GUIDE',
    cropId: article?.crop ? String(article.crop.id) : '',
    cropStage: article?.cropStage ?? '',
    topic: article?.topic ?? '',
    language: article?.language ?? 'SI',
    title: article?.title ?? '',
    body: article?.body ?? '',
    sourceName: article?.sourceName ?? '',
    sourceUrl: article?.sourceUrl ?? '',
    sourcePublishedOn: article?.sourcePublishedOn ?? '',
    districtIds: (article?.districtIds ?? []).map(String),
    officerAdvised: article?.officerAdvised ?? false,
    reason: '',
    safetyWordingChecked: false,
  }
}

/**
 * The text, tags and source of a guidance article (ATC-042). Only approved material is used:
 * the form reminds the writer never to invent advice, amounts or doses.
 */
export function GuidanceArticleForm({
  mode,
  article,
  crops,
  districts,
  officerTopics,
  cropsUnavailable,
  submitLabel,
  pending,
  onSave,
  onUnsavedChange,
}: Readonly<GuidanceArticleFormProps>) {
  const { t, i18n } = useTranslation('guidance')
  const districtsHintId = useId()
  const districtsErrorId = useId()
  const officerErrorId = useId()
  const today = guidanceToday()
  const correcting = mode === 'correct'
  const schema = useMemo(
    () => guidanceArticleSchema({ today, sourceRequired: correcting, reasonRequired: correcting }),
    [today, correcting],
  )
  const {
    control,
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors, isDirty },
  } = useForm<GuidanceArticleValues>({
    resolver: zodResolver(schema),
    defaultValues: startValues(article),
  })
  useEffect(() => onUnsavedChange?.(isDirty), [isDirty, onUnsavedChange])

  const [topic, officerAdvised, title, body] = useWatch({
    control,
    name: ['topic', 'officerAdvised', 'title', 'body'],
  })
  // The server can ask for the check when this screen could not know that it is needed
  const [checkAsked, setCheckAsked] = useState(false)
  const checkNeeded =
    checkAsked ||
    (correcting &&
      article !== undefined &&
      correctionNeedsCheck(article, { topic, officerAdvised, title, body }, officerTopics))
  const alwaysAdvised = officerTopics.some((officerTopic) => officerTopic === topic)

  const submit = handleSubmit(async (values) => {
    if (checkNeeded && !values.safetyWordingChecked) {
      markRefusedFields(
        { setError, getFieldState },
        ['safetyWordingChecked'],
        'safetyCheckRequired',
      )
      return
    }
    try {
      // A tick that is no longer shown is not sent
      await onSave({ ...values, safetyWordingChecked: checkNeeded && values.safetyWordingChecked })
    } catch (error) {
      setCheckAsked((asked) => asked || asksForSafetyCheck(error))
      const refused = invalidFields(error)
      markRefusedFields(
        { setError, getFieldState },
        FIELDS.filter((field) => refused.includes(field)),
        (name) => (name === 'safetyWordingChecked' ? 'safetyCheckRequired' : 'serverInvalid'),
      )
      // Other failures are shown by the page (ActionError)
    }
  })

  const field = (name: FieldName) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`admin.errors.${message as GuidanceErrorKey}`) : undefined,
      ...register(name),
    }
  }

  // A deactivated crop is not in the list (ATC-098), but an article that has it can keep it
  const savedCrop = article?.crop
  const cropChoices =
    savedCrop && !crops.some((crop) => crop.id === savedCrop.id) ? [...crops, savedCrop] : crops
  const cropName = (crop: GuidanceCrop) => (i18n.language === 'si' && crop.nameSi) || crop.nameEn

  return (
    <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
      <div className={styles.fields}>
        <Select label={t('admin.field.type')} {...field('articleType')}>
          {ARTICLE_TYPES.map((type) => (
            <option key={type} value={type}>
              {t(`type.${type}`)}
            </option>
          ))}
        </Select>
        <Select
          label={t('admin.field.language')}
          hint={correcting ? t('admin.field.languageFixed') : undefined}
          disabled={correcting}
          {...field('language')}
        >
          {LANGUAGES.map((language) => (
            <option key={language} value={language}>
              {t(`admin.language.${language}`)}
            </option>
          ))}
        </Select>
        <Select label={t('admin.field.topic')} {...field('topic')}>
          <option value="">{t('admin.field.choose')}</option>
          {TOPICS.map((topic) => (
            <option key={topic} value={topic}>
              {t(`topic.${topic}`)}
            </option>
          ))}
        </Select>
        <Select
          label={t('admin.field.crop')}
          hint={t('admin.field.cropHint')}
          disabled={cropsUnavailable}
          {...field('cropId')}
        >
          <option value="">{t('list.allCrops')}</option>
          {cropChoices.map((crop) => (
            <option key={crop.id} value={String(crop.id)}>
              {cropName(crop)}
            </option>
          ))}
        </Select>
        <Select label={t('admin.field.stage')} {...field('cropStage')}>
          <option value="">{t('filters.allStages')}</option>
          {STAGES.map((stage) => (
            <option key={stage} value={stage}>
              {t(`stage.${stage}`)}
            </option>
          ))}
        </Select>
      </div>

      <Input
        label={t('admin.field.title')}
        maxLength={LIMITS.title}
        autoComplete="off"
        {...field('title')}
      />
      <Textarea
        label={t('admin.field.body')}
        hint={t('admin.field.bodyHint')}
        rows={10}
        maxLength={LIMITS.body}
        {...field('body')}
      />

      <fieldset className={styles.fieldset}>
        <legend className={styles.legend}>{t('admin.field.sourceTitle')}</legend>
        <p className={styles.note}>{t('admin.field.sourceNote')}</p>
        <div className={styles.fields}>
          <Input
            label={t('admin.field.sourceName')}
            hint={correcting ? undefined : t('admin.field.sourceNameHint')}
            maxLength={LIMITS.source}
            autoComplete="off"
            {...field('sourceName')}
          />
          <Input
            type="url"
            inputMode="url"
            label={t('admin.field.sourceUrl')}
            maxLength={LIMITS.link}
            autoComplete="off"
            {...field('sourceUrl')}
          />
          <Input
            type="date"
            label={t('admin.field.sourceDate')}
            max={today}
            {...field('sourcePublishedOn')}
          />
        </div>
      </fieldset>

      <fieldset
        className={styles.fieldset}
        aria-describedby={
          errors.districtIds ? `${districtsHintId} ${districtsErrorId}` : districtsHintId
        }
      >
        <legend className={styles.legend}>{t('admin.field.districtsTitle')}</legend>
        <p id={districtsHintId} className={styles.note}>
          {t('admin.field.districtsHint')}
        </p>
        <div className={styles.checks}>
          {districts.map((district) => (
            <label key={district.id} className={styles.check}>
              <input type="checkbox" value={String(district.id)} {...register('districtIds')} />
              {districtName(district, i18n.language)}
            </label>
          ))}
        </div>
        {errors.districtIds && (
          <p id={districtsErrorId} className={styles.error}>
            {t(
              `admin.errors.${(errors.districtIds.message ?? 'serverInvalid') as GuidanceErrorKey}`,
            )}
          </p>
        )}
      </fieldset>

      <fieldset className={styles.fieldset}>
        <legend className={styles.legend}>{t('admin.field.officerTitle')}</legend>
        {alwaysAdvised ? (
          <p className={styles.note}>{t('admin.field.officerAlways')}</p>
        ) : (
          <>
            <p className={styles.note}>{t('admin.field.officerHint')}</p>
            <label className={styles.check}>
              <input
                type="checkbox"
                aria-invalid={errors.officerAdvised ? true : undefined}
                aria-describedby={errors.officerAdvised ? officerErrorId : undefined}
                {...register('officerAdvised')}
              />
              {t('admin.field.officerAdvised')}
            </label>
          </>
        )}
        {errors.officerAdvised && (
          <p id={officerErrorId} className={styles.error}>
            {t('admin.errors.serverInvalid')}
          </p>
        )}
      </fieldset>

      {checkNeeded && <SafetyCheck {...field('safetyWordingChecked')} />}

      {correcting && (
        <Textarea
          label={t('admin.field.correctionReason')}
          hint={t('admin.field.reasonHint')}
          rows={3}
          {...field('reason')}
        />
      )}

      <Button type="submit" disabled={pending} withIcon>
        {submitLabel}
      </Button>
    </form>
  )
}
