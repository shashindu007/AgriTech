import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { FileUpload } from '../../../components/files'
import { Alert, Button, Input } from '../../../components/ui'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useSaveApplication, type Application } from '../api/application'
import { useRegisterFormOptions } from '../api/registration'
import {
  EMPTY_PROFILE,
  profileSchemas,
  type ErrorKey,
  type ProfileFormValues,
} from '../schemas/registerSchema'
import styles from './AccountForm.module.css'
import { ProfileFields } from './ProfileFields'
import { dealerDetails, officerDetails } from './profileValues'
import { invalidFields } from './serverFields'

const FIELDS = [
  'fullName',
  'businessName',
  'registrationNumber',
  'officerNumber',
  'districtId',
  'serviceArea',
  'phone',
] as const

/** The same number as on the server (ApplicationResponse) */
const MAX_PHOTOS = 3

type ApplicationFormProps = {
  application: Application
  onDone: () => void
}

/** Correct the details, add photos of documents, and ask for approval (ATC-008). */
export function ApplicationForm({ application, onDone }: Readonly<ApplicationFormProps>) {
  const { t } = useTranslation('accounts')
  const role = application.role === 'OFFICER' ? 'OFFICER' : 'DEALER'
  const lists = useRegisterFormOptions()
  const save = useSaveApplication()
  const [fileIds, setFileIds] = useState(application.fileIds ?? [])
  const [uploading, setUploading] = useState(false)
  const details = application.dealer ?? application.officer
  const {
    register: field,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<ProfileFormValues>({
    resolver: zodResolver(profileSchemas[role]),
    // The drop-down has no options before the list is there, so the district is set again then
    values: {
      ...EMPTY_PROFILE,
      fullName: application.fullName ?? '',
      businessName: application.dealer?.businessName ?? '',
      registrationNumber: application.dealer?.registrationNumber ?? '',
      officerNumber: application.officer?.officerNumber ?? '',
      serviceArea: application.officer?.serviceArea ?? '',
      districtId: lists.data && details?.districtId ? String(details.districtId) : '',
      phone: details?.phone ?? '',
    },
    resetOptions: { keepDirtyValues: true },
  })

  const onSubmit = handleSubmit((form) => {
    const fullName = form.fullName.trim()
    save.mutate(
      role === 'DEALER'
        ? { role, values: { fullName, profile: dealerDetails(form), fileIds } }
        : { role, values: { fullName, profile: officerDetails(form), fileIds } },
      {
        onSuccess: onDone,
        onError: (error) => {
          const refused = invalidFields(error)
          markRefusedFields(
            { setError, getFieldState },
            FIELDS.filter((known) => refused.includes(known)),
            'serverInvalid',
          )
        },
      },
    )
  })

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as ErrorKey}`) : undefined
  const refused = invalidFields(save.error)
  const approved = save.error instanceof ApiError && save.error.status === 409

  return (
    <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      {lists.isError && <Alert tone="error">{t('errors.listsError')}</Alert>}
      <Input
        label={t('register.fullName')}
        autoComplete="name"
        maxLength={100}
        error={errorText(errors.fullName?.message)}
        {...field('fullName')}
      />
      <ProfileFields kind={role} field={field} error={(name) => errorText(errors[name]?.message)} />
      <FileUpload
        label={t('application.documents')}
        hint={t('application.documentsHint')}
        purpose="VERIFICATION_DOCUMENT"
        value={fileIds}
        onChange={setFileIds}
        onUploadingChange={setUploading}
        max={MAX_PHOTOS}
        error={
          refused.some((name) => name.startsWith('fileIds')) ? t('errors.photosInvalid') : undefined
        }
      />
      {save.isError && refused.length === 0 && (
        <Alert tone="error">
          {approved ? t('errors.alreadyApproved') : t('errors.profileNotSaved')}
        </Alert>
      )}
      {application.verification?.status === 'PENDING' && (
        <Alert tone="warning">{t('application.resendHint')}</Alert>
      )}
      <div className={styles.buttons}>
        <Button type="submit" disabled={save.isPending || uploading || !lists.data}>
          {save.isPending ? t('application.sending') : t('application.send')}
        </Button>
        <Button variant="secondary" disabled={save.isPending} onClick={onDone}>
          {t('buyer.cancel')}
        </Button>
      </div>
    </form>
  )
}
