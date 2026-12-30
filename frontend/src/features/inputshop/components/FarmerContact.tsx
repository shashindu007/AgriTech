import { useTranslation } from 'react-i18next'
import { Card } from '../../../components/ui'
import { formatPhone } from '../../../lib/phone'
import type { ReceivedOrderDetails } from '../api/receivedOrders'
import styles from './Products.module.css'

/** How to reach the farmer: only what they chose to share (ATC-006, ATC-083). */
export function FarmerContact({ farmer }: Readonly<Pick<ReceivedOrderDetails, 'farmer'>>) {
  const { t } = useTranslation('dealerOrders')
  const { name, phone, email, village } = farmer ?? {}
  const facts = [
    name && { label: t('farmer.name'), value: name },
    phone && { label: t('farmer.phone'), value: formatPhone(phone), link: `tel:${phone}` },
    email && { label: t('farmer.email'), value: email, link: `mailto:${email}` },
    village && { label: t('farmer.village'), value: village },
  ].filter((fact) => !!fact)

  return (
    <Card title={t('farmer.title')} className={styles.card}>
      {facts.length === 0 ? (
        <p className={styles.text}>{t('farmer.nothingShared')}</p>
      ) : (
        <dl className={styles.facts}>
          {facts.map(({ label, value, link }) => (
            <div key={label}>
              <dt>{label}</dt>
              <dd>
                {link ? (
                  <a href={link} className={styles.shopLink}>
                    {value}
                  </a>
                ) : (
                  value
                )}
              </dd>
            </div>
          ))}
        </dl>
      )}
    </Card>
  )
}
