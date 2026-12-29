import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { Button, PageHeader } from '../../../components/ui'
import { DeskList } from '../components/DeskList'
import styles from '../components/AdminGuidance.module.css'

/** The local advice an agricultural officer wrote, in any status (ATC-041). */
export function MyGuidanceListPage() {
  const { t } = useTranslation('guidance')
  const navigate = useNavigate()
  return (
    <div className={styles.page}>
      <Link to="/guidance" className={styles.back}>
        {t('mine.toGuidance')}
      </Link>
      <PageHeader
        title={t('mine.title')}
        subtitle={t('mine.intro')}
        actions={
          <Button withIcon onClick={() => void navigate('new')}>
            {t('mine.new')}
          </Button>
        }
      />
      <DeskList desk="mine" emptyText={t('mine.emptyText')} />
    </div>
  )
}
