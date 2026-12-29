import { useTranslation } from 'react-i18next'
import { Alert } from '../../../components/ui'
import type { ArticleStep } from '../hooks/useArticleSteps'

/** Says which step worked. Nothing is shown before the first one. */
export function StepDone({ done }: Readonly<{ done?: ArticleStep }>) {
  const { t } = useTranslation('guidance')
  return done ? (
    <Alert tone="success" title={t(`admin.done.${done}`)}>
      {t(`admin.done.${done}Text`)}
    </Alert>
  ) : null
}
