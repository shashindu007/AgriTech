import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { StoredPhoto } from '../../../components/files/StoredPhoto'
import { Alert, Badge, Button, Card } from '../../../components/ui'
import { daysSince, formatUpdatedAt } from '../../../lib/format'
import type { Decision, VerificationItem, VerificationStatus } from '../api/verificationQueries'
import { ReasonForm } from './ReasonForm'
import styles from './Verification.module.css'

const SRI_LANKA_OFFSET_MS = 5.5 * 60 * 60 * 1000

type VerificationCardProps = {
  item: VerificationItem
  status: VerificationStatus
  district: string
  saving: boolean
  onDecide: (decision: Decision) => void
}

/** One request with everything needed to decide. Every decision takes a second tap. */
export function VerificationCard({
  item,
  status,
  district,
  saving,
  onDecide,
}: Readonly<VerificationCardProps>) {
  const { t } = useTranslation('admin')
  const [step, setStep] = useState<'approve' | 'reject' | 'remove' | null>(null)
  const id = item.id ?? 0
  const name = item.fullName ?? ''
  const role = (item.role ?? 'BUYER') as 'FARMER' | 'BUYER' | 'DEALER' | 'OFFICER'
  // Farmers and buyers have their role anyway: checked by phone, not with documents
  const badgeOnly = role === 'FARMER' || role === 'BUYER'
  const requested = item.requestedAt ?? ''
  const fileIds = item.fileIds ?? []
  // The server refuses this approval too
  const noPhone = badgeOnly && !item.phone

  const details = [
    { label: t('verification.field.email'), value: item.email },
    { label: t('verification.field.phone'), value: item.phone },
    { label: t('verification.field.district'), value: district },
    { label: t('verification.field.village'), value: item.village },
    { label: t('verification.field.farmingSince'), value: item.farmingSince },
    { label: t('verification.field.businessName'), value: item.businessName },
    { label: t('verification.field.registrationNumber'), value: item.registrationNumber },
    { label: t('verification.field.officerNumber'), value: item.officerNumber },
    { label: t('verification.field.serviceArea'), value: item.serviceArea },
  ].filter(({ value }) => value)

  const age = () => {
    // The day in Sri Lanka on which the user asked
    const day = new Date(Date.parse(requested) + SRI_LANKA_OFFSET_MS).toISOString().slice(0, 10)
    const days = daysSince(day)
    return days > 0 ? t('verification.waiting', { count: days }) : t('verification.today')
  }

  return (
    <Card title={name} action={<Badge>{t(`verification.role.${role}`)}</Badge>}>
      {requested && (
        <p className={styles.text}>
          {t('verification.asked', { date: formatUpdatedAt(requested) })}
          {status === 'PENDING' && ` · ${age()}`}
        </p>
      )}
      <dl className={styles.details}>
        {details.map(({ label, value }) => (
          <div key={label}>
            <dt>{label}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      {!badgeOnly && <Documents fileIds={fileIds} name={name} />}
      {noPhone && status === 'PENDING' && <Alert tone="warning">{t('verification.noPhone')}</Alert>}

      {item.own && status === 'PENDING' && <Alert tone="warning">{t('verification.own')}</Alert>}

      {step === null && !(item.own && status === 'PENDING') && (
        <div className={styles.buttons}>
          {status === 'PENDING' ? (
            <>
              {!noPhone && (
                <Button onClick={() => setStep('approve')}>{t('verification.approve')}</Button>
              )}
              <Button variant="secondary" onClick={() => setStep('reject')}>
                {t('verification.reject')}
              </Button>
            </>
          ) : (
            <Button variant="secondary" onClick={() => setStep('remove')}>
              {t('verification.remove')}
            </Button>
          )}
        </div>
      )}

      {step === 'approve' && (
        <div className={styles.step}>
          <p className={styles.question}>{t('verification.confirmApprove', { name })}</p>
          <div className={styles.buttons}>
            <Button disabled={saving} onClick={() => onDecide({ id, action: 'approve' })}>
              {saving ? t('verification.saving') : t('verification.approveYes')}
            </Button>
            <Button variant="secondary" disabled={saving} onClick={() => setStep(null)}>
              {t('verification.cancel')}
            </Button>
          </div>
        </div>
      )}

      {(step === 'reject' || step === 'remove') && (
        <div className={styles.step}>
          <p className={styles.question}>{t(`verification.${step}Title`, { name })}</p>
          {step === 'remove' && !badgeOnly && (
            <Alert tone="warning">{t('verification.removeRoleHint')}</Alert>
          )}
          <ReasonForm
            action={step}
            name={name}
            saving={saving}
            onSubmit={(reason) => onDecide({ id, action: step, reason })}
            onCancel={() => setStep(null)}
          />
        </div>
      )}
    </Card>
  )
}

/** The photos of documents. A tap shows one over the whole width, to read the numbers. */
function Documents({ fileIds, name }: Readonly<{ fileIds: number[]; name: string }>) {
  const { t } = useTranslation('admin')
  const [large, setLarge] = useState<number | null>(null)

  if (fileIds.length === 0) {
    return <Alert tone="warning">{t('verification.noDocuments')}</Alert>
  }

  return (
    <ul className={styles.photos} aria-label={t('verification.documents')}>
      {fileIds.map((fileId, index) => (
        <li key={fileId} className={large === fileId ? styles.large : undefined}>
          <button
            type="button"
            className={styles.photoButton}
            aria-pressed={large === fileId}
            onClick={() => setLarge(large === fileId ? null : fileId)}
          >
            <StoredPhoto
              fileId={fileId}
              alt={t('verification.document', { number: index + 1, name })}
            />
          </button>
        </li>
      ))}
    </ul>
  )
}
