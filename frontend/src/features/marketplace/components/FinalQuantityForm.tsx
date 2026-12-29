import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Input, Tile } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import { markRefusedFields } from '../../../lib/refusedFields'
import type { Order } from '../api/queries'
import { offerTotal } from '../schemas/offerSchemas'
import {
  finalQuantitySchema,
  type FinalQuantityErrorKey,
  type FinalQuantityValues,
} from '../schemas/orderSchemas'
import formStyles from './ListingForm.module.css'
import offerStyles from './OfferForm.module.css'

type FinalQuantityFormProps = {
  order: Order
  saving: boolean
  /** @param markRefused marks the quantity as wrong, when only the server refuses it */
  onSend: (quantity: number, markRefused: () => void) => void
  /** Missing when there is nothing to go back to: nobody entered a quantity yet */
  onCancel?: () => void
}

/** How much was really handed over, with the total for it (ATC-071). The server calculates it again. */
export function FinalQuantityForm({
  order,
  saving,
  onSend,
  onCancel,
}: Readonly<FinalQuantityFormProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const unit = nameIn(order.unit, i18n.language)
  const agreed = order.quantity ?? 0
  const amount = `${formatQuantity(agreed)} ${unit}`
  const {
    control,
    register,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<FinalQuantityValues>({
    resolver: zodResolver(finalQuantitySchema({ agreed, counted: order.unitKind === 'COUNT' })),
    defaultValues: { finalQuantity: String(order.finalQuantity ?? agreed) },
  })
  const quantity = useWatch({ control, name: 'finalQuantity' })
  const total = offerTotal(String(order.unitPrice ?? 0), quantity)

  const errorKey = errors.finalQuantity?.message as FinalQuantityErrorKey | undefined
  const errorText = () => {
    if (!errorKey) return undefined
    return errorKey === 'tooMuch'
      ? t('orders.final.tooMuch', { amount })
      : t(`offer.error.${errorKey}`)
  }
  const markRefused = () =>
    markRefusedFields(
      { setError, getFieldState },
      ['finalQuantity'],
      'notAccepted' satisfies FinalQuantityErrorKey,
    )

  return (
    <form
      className={`${formStyles.form} ${offerStyles.form}`}
      noValidate
      onSubmit={(event) =>
        void handleSubmit((values) => onSend(Number(values.finalQuantity), markRefused))(event)
      }
    >
      <Input
        inputMode="decimal"
        autoComplete="off"
        label={t('orders.final.label', { unit })}
        hint={t('orders.final.hint', { amount })}
        // The button that opened the form is gone
        autoFocus={onCancel !== undefined}
        error={errorText()}
        {...register('finalQuantity')}
      />
      <Tile className={offerStyles.total}>
        {total === null ? (
          <p>{t('orders.final.noTotal')}</p>
        ) : (
          <p>
            {t('orders.final.total')}:{' '}
            <span className={offerStyles.amount}>{formatRupees(total)}</span>
          </p>
        )}
      </Tile>
      <div className={formStyles.buttons}>
        <Button type="submit" disabled={saving}>
          {t(saving ? 'answer.saving' : 'orders.final.send')}
        </Button>
        {onCancel && (
          <Button variant="secondary" onClick={onCancel} disabled={saving}>
            {t('offer.cancel')}
          </Button>
        )}
      </div>
    </form>
  )
}
