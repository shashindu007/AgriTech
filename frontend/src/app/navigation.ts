// The app's menus and layout texts, all in one place.
//
// For now the texts are in English here. When the i18n setup (react-i18next, Work Plan:
// Winuka) is merged, replace each text with a translation key (si, en and ta files) and
// read it with t(...). Nothing else needs to change: the layout gets the texts as props.
import {
  HomeIcon,
  MarketIcon,
  PricesIcon,
  ProfileIcon,
  SproutIcon,
  type AppLayoutLabels,
  type NavItem,
} from '../components/ui'

export const layoutLabels: AppLayoutLabels = {
  appName: 'AgriTech Connect',
  skipToContent: 'Skip to the page',
  mainMenu: 'Main menu',
  phoneMenu: 'Menu',
}

/** Header menu on PC (Final UI · PC · Home) */
export const mainNav: Pick<NavItem, 'to' | 'label'>[] = [
  { to: '/', label: 'Home' },
  { to: '/farm', label: 'My farm' },
  { to: '/market', label: 'Market' },
  { to: '/prices', label: 'Prices' },
  { to: '/weather', label: 'Weather' },
  { to: '/guidance', label: 'Guidance' },
]

/** Bottom menu on phone: 5 items (docs/rules/ui-design.md) */
export const phoneNav: NavItem[] = [
  { to: '/', label: 'Home', icon: HomeIcon },
  { to: '/farm', label: 'Farm', icon: SproutIcon },
  { to: '/market', label: 'Market', icon: MarketIcon },
  { to: '/prices', label: 'Prices', icon: PricesIcon },
  { to: '/profile', label: 'Profile', icon: ProfileIcon },
]

/** Page titles until the real feature pages exist */
export const pageTitles = {
  home: 'Home',
  farm: 'My farm',
  market: 'Market',
  prices: 'Reference prices',
  guidance: 'Guidance',
  profile: 'Profile',
  openListings: 'See my listings',
  openWeather: 'See the weather forecast',
  comingSoon: 'This page is coming soon.',
  notFound: 'Page not found',
  notFoundText: 'This page does not exist. It may have moved.',
  backHome: 'Go to Home',
}
