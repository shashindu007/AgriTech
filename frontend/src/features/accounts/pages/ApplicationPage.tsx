import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { refreshAccessToken } from '../../../api/client'
import { StoredPhoto } from '../../../components/files'
import { Alert, Badge, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { VerificationRules } from '../../../components/verification/VerificationRules'
import { nameIn } from '../../../lib/names'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { useApplication, type Application } from '../api/application'
import { useRegisterFormOptions } from '../api/registration'
import { ApplicationForm } from '../components/ApplicationForm'
import styles from './AccountPages.module.css'

const TONES = {
  PENDING: { badge: 'alert', alert: 'warning' },
  APPROVED: { badge: 'green', alert: 'success' },
  REJECTED: { badge: 'error', alert: 'error' },
  REMOVED: { badge: 'error', alert: 'error' },
} as const

/**
 * What a dealer or officer sees until an administrator approves the account, and the reason when
 * it was refused (ATC-008). The tools stay locked because the user has no role yet.
 */
export function ApplicationPage() {
  const { t } = useTranslation('accounts')
  const application = useApplication()
  const user = useSessionStore((state) => state.user)
  const role = application.data?.role
  // The decision came after the sign-in: ask for an access token with the new role
  const roleIsNew =
    application.data?.verification?.status === 'APPROVED' &&
    role !== undefined &&
    !hasAnyRole(user, [role])

  useEffect(() => {
    if (roleIsNew) void refreshAccessToken()
  }, [roleIsNew])

  return (
    <div className={styles.page}>
      <PageHeader title={t('application.title')} />
      {content()}
    </div>
  )

  function content() {
    if (application.isPending) {
      return <p role="status">{t('application.loading')}</p>
    }
    if (application.data === undefined) {
      return (
        <EmptyState
          title={t('errors.profileNotLoaded')}
          action={<Button onClick={() => void application.refetch()}>{t('buyer.tryAgain')}</Button>}
        />
      )
    }
    if (application.data === null) {
      return <EmptyState title={t('application.none')} text={t('application.noneText')} />
    }
    return <ApplicationDetails application={application.data} />
  }
}

function ApplicationDetails({ application }: Readonly<{ application: Application }>) {
  const { t, i18n } = useTranslation('accounts')
  const lists = useRegisterFormOptions()
  const [editing, setEditing] = useState(false)
  const { role = 'DEALER', dealer, officer, fileIds = [], verification } = application
  const found = verification?.status ?? 'PENDING'
  const status = found === 'NONE' ? 'PENDING' : found
  const details = dealer ?? officer
  const district = lists.data?.districts?.find(({ id }) => id === details?.districtId)
  const kind = role === 'OFFICER' ? 'OFFICER' : 'DEALER'

  return (
    <>
      <Alert tone={TONES[status].alert} title={t(`application.states.${status}.title`)}>
        {t(`application.states.${status}.text`, { reason: verification?.reason })}
        {/* Why an administrator removed the approval (ATC-091) */}
        {status === 'REMOVED' && verification?.reason && (
          <p>{t('application.states.REJECTED.text', { reason: verification.reason })}</p>
        )}
      </Alert>
      <Card
        title={t('application.details')}
        className={styles.card}
        action={<Badge tone={TONES[status].badge}>{t(`application.states.${status}.badge`)}</Badge>}
      >
        {editing && status !== 'APPROVED' ? (
          <ApplicationForm application={application} onDone={() => setEditing(false)} />
        ) : (
          <>
            <dl className={styles.details}>
              <dt>{t('application.role')}</dt>
              <dd>{t(`register.kinds.${kind}`)}</dd>
              <dt>{t('register.fullName')}</dt>
              <dd>{application.fullName}</dd>
              {dealer && (
                <>
                  <dt>{t('profileFields.dealerBusinessName')}</dt>
                  <dd>{dealer.businessName}</dd>
                  <dt>{t('profileFields.registrationNumber')}</dt>
                  <dd>{dealer.registrationNumber}</dd>
                </>
              )}
              {officer && (
                <>
                  <dt>{t('profileFields.officerNumber')}</dt>
                  <dd>{officer.officerNumber}</dd>
                </>
              )}
              <dt>
                {dealer ? t('profileFields.dealerDistrict') : t('profileFields.officerDistrict')}
              </dt>
              <dd>{nameIn(district, i18n.language) || '…'}</dd>
              {officer?.serviceArea && (
                <>
                  <dt>{t('profileFields.serviceArea')}</dt>
                  <dd>{officer.serviceArea}</dd>
                </>
              )}
              <dt>{t('buyer.phone')}</dt>
              <dd>{details?.phone ?? t('buyer.notGiven')}</dd>
              <dt>{t('application.documents')}</dt>
              <dd>
                {fileIds.length === 0 && t('application.noDocuments')}
                <span className={styles.photos}>
                  {fileIds.map((fileId, index) => (
                    <StoredPhoto
                      key={fileId}
                      fileId={fileId}
                      alt={t('application.document', { number: index + 1 })}
                    />
                  ))}
                </span>
              </dd>
            </dl>
            {status !== 'APPROVED' && (
              <div>
                <Button
                  variant={status === 'PENDING' ? 'secondary' : 'primary'}
                  onClick={() => setEditing(true)}
                >
                  {status === 'PENDING' ? t('application.edit') : t('application.correct')}
                </Button>
              </div>
            )}
          </>
        )}
      </Card>
      <VerificationRules roles={[kind]} className={styles.card} />
    </>
  )
}
