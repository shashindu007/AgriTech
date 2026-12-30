import { useTranslation } from 'react-i18next'
import { Link, Navigate } from 'react-router'
import { refreshAccessToken } from '../../api/client'
import { Button, Card, EmptyState, PageHeader } from '../../components/ui'
import { HomeReminders } from '../../features/crops'
import { HomeOrders } from '../../features/marketplace'
import { HomePrices } from '../../features/prices'
import { CropAlerts } from '../../features/weather'
import { hasAnyRole, hasNoRole, useSessionStore } from '../../stores/session'
import {
  ADMIN_ROLES,
  BUY_ROLES,
  FARM_ROLES,
  OFFICER_ROLES,
  ORDER_ROLES,
  SHOP_ROLES,
  SUPPLY_ROLES,
  WEATHER_ROLES,
} from '../navigation'
import styles from './HomePage.module.css'

type LinkCardProps = { title: string; text?: string; to: string; link: string }

/** A card that only leads to another page */
function LinkCard({ title, text, to, link }: Readonly<LinkCardProps>) {
  return (
    <Card title={title}>
      {text && <p className={styles.text}>{text}</p>}
      <Link to={to} className={styles.link}>
        {link}
      </Link>
    </Card>
  )
}

/**
 * The first page. Each role sees its own cards, and someone with two roles sees each card once.
 * The features give their own cards; this page only puts them together.
 */
export function HomePage() {
  const { t } = useTranslation()
  const status = useSessionStore((state) => state.status)
  const user = useSessionStore((state) => state.user)

  // A dealer or officer who is not approved yet has only the application page (ATC-008)
  if (status === 'signedIn' && hasNoRole(user)) {
    return <Navigate to="/application" replace />
  }
  return (
    <>
      <PageHeader title={t('nav.home')} />
      {content()}
    </>
  )

  function content() {
    if (status === 'checking') {
      return <p role="status">{t('access.checking')}</p>
    }
    if (status === 'unreachable') {
      return (
        <EmptyState
          title={t('access.unreachableTitle')}
          text={t('access.unreachableText')}
          action={<Button onClick={() => void refreshAccessToken()}>{t('access.tryAgain')}</Button>}
        />
      )
    }
    if (status === 'signedOut') {
      return (
        <Card title={t('home.welcomeTitle')}>
          <p className={styles.text}>{t('home.welcomeText')}</p>
          <p className={styles.links}>
            <Link to="/register" className={styles.link}>
              {t('home.register')}
            </Link>
            <Link to="/sign-in" className={styles.link}>
              {t('nav.signIn')}
            </Link>
          </p>
        </Card>
      )
    }
    const farmer = hasAnyRole(user, FARM_ROLES)
    const buyer = hasAnyRole(user, BUY_ROLES)
    return (
      // A new key for another user, so nothing kept for the last one stays on the screen
      <div key={user?.id} className={styles.cards}>
        {farmer && <HomeReminders />}
        {farmer && <CropAlerts />}
        {buyer && (
          <>
            <LinkCard
              title={t('home.marketTitle')}
              text={t('home.marketText')}
              to="/market"
              link={t('home.searchMarket')}
            />
            <LinkCard
              title={t('home.offersTitle')}
              text={t('home.offersText')}
              to="/market/offers"
              link={t('home.seeOffers')}
            />
          </>
        )}
        {hasAnyRole(user, ORDER_ROLES) && <HomeOrders />}
        {(farmer || buyer) && <HomePrices />}
        {/* Farm supplies are in no menu: the menus are as in the Final UI */}
        {hasAnyRole(user, SUPPLY_ROLES) && (
          <LinkCard
            title={t('home.suppliesTitle')}
            text={t('home.suppliesText')}
            to="/supplies"
            link={t('home.openSupplies')}
          />
        )}
        {/* The orders a dealer received are in no menu either */}
        {hasAnyRole(user, SHOP_ROLES) && (
          <LinkCard
            title={t('home.dealerOrdersTitle')}
            text={t('home.dealerOrdersText')}
            to="/shop/orders"
            link={t('home.openDealerOrders')}
          />
        )}
        {hasAnyRole(user, SHOP_ROLES) && (
          <LinkCard
            title={t('home.shopTitle')}
            text={t('home.shopText')}
            to="/shop"
            link={t('home.openShop')}
          />
        )}
        {hasAnyRole(user, OFFICER_ROLES) && (
          <>
            <LinkCard
              title={t('home.myAdviceTitle')}
              text={t('home.myAdviceText')}
              to="/guidance/mine"
              link={t('home.openMyAdvice')}
            />
            <LinkCard
              title={t('home.guidanceTitle')}
              to="/guidance"
              link={t('home.openGuidance')}
            />
          </>
        )}
        {hasAnyRole(user, SHOP_ROLES) && (
          <LinkCard
            title={t('home.productsTitle')}
            text={t('home.productsText')}
            to="/my-products"
            link={t('home.openProducts')}
          />
        )}
        {hasAnyRole(user, ADMIN_ROLES) && (
          <LinkCard title={t('home.adminTitle')} to="/admin" link={t('home.openAdmin')} />
        )}
        {/* The phone menu has no place for Weather or Announcements, so phones open them here */}
        {hasAnyRole(user, WEATHER_ROLES) && (
          <LinkCard title={t('home.weatherTitle')} to="/weather" link={t('page.openWeather')} />
        )}
        <LinkCard
          title={t('home.announcementsTitle')}
          to="/announcements"
          link={t('page.openAnnouncements')}
        />
      </div>
    )
  }
}
