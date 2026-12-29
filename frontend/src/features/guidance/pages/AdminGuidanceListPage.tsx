import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { Button, PageHeader } from '../../../components/ui'
import { DeskList } from '../components/DeskList'
import styles from '../components/AdminGuidance.module.css'

/**
 * Guidance for administrators (ATC-042): every article in any status, newest change first.
 * "In review" is the review queue. Only administrators may open it; the server checks this on
 * every request.
 */
export function AdminGuidanceListPage() {
  const { t } = useTranslation('guidance')
  const navigate = useNavigate()
  return (
    <div className={styles.page}>
      <PageHeader
        title={t('admin.list.title')}
        subtitle={t('admin.list.intro')}
        actions={
          <Button withIcon onClick={() => void navigate('new')}>
            {t('admin.list.new')}
          </Button>
        }
      />
      <DeskList desk="admin" emptyText={t('admin.list.emptyText')}>
        <Link to="/admin/announcements" className={styles.back}>
          {t('admin.list.announcements')}
        </Link>
      </DeskList>
    </div>
  )
}
