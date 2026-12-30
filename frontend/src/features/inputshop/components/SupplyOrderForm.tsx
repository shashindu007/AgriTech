import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, Select, Textarea } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import { totalOf } from '../../../lib/money'
import { usePlaceOrder, type PlacedOrder, type SupplyOrderKind } from '../api/placedOrders'
import type { Supply } from '../api/supplies'
import {
  COLLECTIONS,
  isPackages,
  MESSAGE_MAX,
  supplyOrderSchema,
  type SupplyOrderErrorKey,
  type SupplyOrderValues,
} from '../schemas/supplyOrderSchema'
import styles from './Products.module.css'

type SupplyOrderFormProps = {
  kind: SupplyOrderKind
  product: Supply
  onSent: (sent: PlacedOrder) => void
  onCancel: () => void
}

/** An order with quantity and collection, or a question to the dealer (ATC-082). */
export function SupplyOrderForm({
  kind,
  product,
  onSent,
  onCancel,
}: Readonly<SupplyOrderFormProps>) {
  const { t } = useTranslation('supplyOrders')
  const place = usePlaceOrder()
  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm<SupplyOrderValues>({
    resolver: zodResolver(supplyOrderSchema(kind)),
    defaultValues: { quantity: '1', collection: 'PICKUP', message: '' },
  })
  const quantity = useWatch({ control, name: 'quantity' }).trim()
  const price = product.priceLkr ?? 0
  const isOrder = kind === 'ORDER'

  const field = (name: keyof SupplyOrderValues) => {
    const key = errors[name]?.message as SupplyOrderErrorKey | undefined
    return {
      error: key ? t(`form.error.${key}`, { max: MESSAGE_MAX }) : undefined,
      ...register(name),
    }
  }

  const onSubmit = handleSubmit((values) =>
    place.mutate(
      {
        kind,
        productId: product.id ?? 0,
        message: values.message || undefined,
        // The price on the screen: the server refuses the order when it is another one by now
        ...(isOrder && {
          quantity: Number(values.quantity),
          collection: values.collection,
          seenPriceLkr: price,
        }),
      },
      { onSuccess: onSent },
    ),
  )

  return (
    <Card title={t(`form.title.${kind}`)} className={styles.card}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        {isOrder && (
          <div className={styles.fields}>
            <Input
              inputMode="numeric"
              autoComplete="off"
              label={t('form.quantity')}
              hint={t('form.price', { price: formatRupees(price) })}
              {...field('quantity')}
            />
            <Select label={t('form.collection')} {...field('collection')}>
              {COLLECTIONS.map((collection) => (
                <option key={collection} value={collection}>
                  {t(`form.${collection}`)}
                </option>
              ))}
            </Select>
          </div>
        )}
        <Textarea
          rows={4}
          label={t(`form.message.${kind}`)}
          hint={t('form.messageHint')}
          {...field('message')}
        />
        {isOrder && isPackages(quantity) && (
          <p role="status">
            <strong>
              {t('form.total', { total: formatRupees(totalOf(price, Number(quantity))) })}
            </strong>
          </p>
        )}
        <p className={styles.text}>
          {isOrder && `${t('form.noPayment')} `}
          {t('form.shared')} <Link to="/profile">{t('form.openProfile')}</Link>
        </p>
        {place.isError && (
          <Alert tone="error">{t(`problem.${orderProblem(place.error, kind)}`)}</Alert>
        )}
        <div className={styles.buttons}>
          <Button type="submit" disabled={place.isPending}>
            {t(place.isPending ? 'form.sending' : `form.send.${kind}`)}
          </Button>
          <Button variant="secondary" onClick={onCancel} disabled={place.isPending}>
            {t('form.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  )
}

/** Why nothing was sent: a key in supplyOrders.json (problem.*). */
function orderProblem(error: unknown, kind: SupplyOrderKind) {
  const { status, code } = error instanceof ApiError ? error : {}
  if (status === 400) return 'checkFields'
  if (status === 401 || status === 403) return 'noAccess'
  if (status === 404) return 'notFound'
  if (code === 'PRICE_CHANGED') return 'priceChanged'
  if (code === 'OWN_LISTING') return 'ownProduct'
  if (status === 409 && kind === 'ORDER') return 'notEnough'
  return 'sendFailed'
}
