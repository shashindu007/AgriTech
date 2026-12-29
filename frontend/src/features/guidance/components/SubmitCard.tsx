import { useTranslation } from 'react-i18next'
import { Button, Card } from '../../../components/ui'
import type { AdminGuidanceArticle } from '../api/queries'
import styles from './AdminGuidance.module.css'

type SubmitCardProps = {
  article: AdminGuidanceArticle
  pending: boolean
  /** The form has changes that would not be sent */
  unsaved: boolean
  /** The page shows why it failed (ActionError) */
  onSubmit: () => Promise<unknown>
}

/** Sends a saved draft for review. It needs its source first, and every change saved. */
export function SubmitCard({ article, pending, unsaved, onSubmit }: Readonly<SubmitCardProps>) {
  const { t } = useTranslation('guidance')
  const note = article.sourceName ? 'submitNote' : 'submitNeedsSource'
  return (
    <Card title={t('admin.article.submitTitle')}>
      <div className={styles.actions}>
        <p className={styles.intro}>{t(`admin.article.${unsaved ? 'submitNeedsSave' : note}`)}</p>
        <Button
          withIcon
          disabled={pending || unsaved || !article.sourceName}
          onClick={() => void onSubmit().catch(() => {})}
        >
          {t('admin.action.submit')}
        </Button>
      </div>
    </Card>
  )
}
