// The app's menus: which pages each role sees, all in one place (ATC-009). The texts are in
// i18n/locales/*/common.json. The role lists are the same as on the server
// (EndpointPermissionTests); app/router.tsx uses them for the pages too.
import {
  AdminIcon,
  GuidanceIcon,
  HomeIcon,
  MarketIcon,
  PricesIcon,
  ProfileIcon,
  SproutIcon,
  type NavItem,
} from '../components/ui'
import { hasAnyRole, type Role, type SessionStatus, type SessionUser } from '../stores/session'

export const FARM_ROLES: readonly Role[] = ['FARMER']
export const MARKET_ROLES: readonly Role[] = ['FARMER', 'BUYER', 'ADMIN']
export const SELL_ROLES: readonly Role[] = ['FARMER']
export const BUY_ROLES: readonly Role[] = ['BUYER']
export const ORDER_ROLES: readonly Role[] = ['FARMER', 'BUYER']
export const PRICE_ROLES: readonly Role[] = ['FARMER', 'BUYER', 'ADMIN']
export const WEATHER_ROLES: readonly Role[] = ['FARMER', 'ADMIN']
export const GUIDANCE_ROLES: readonly Role[] = ['FARMER', 'OFFICER', 'ADMIN']
export const OFFICER_ROLES: readonly Role[] = ['OFFICER']
export const SHOP_ROLES: readonly Role[] = ['DEALER']
export const SUPPLY_ROLES: readonly Role[] = ['FARMER', 'ADMIN']
export const ADMIN_ROLES: readonly Role[] = ['ADMIN']

type LabelKey =
  | 'nav.home'
  | 'nav.myFarm'
  | 'nav.farm'
  | 'nav.myShop'
  | 'nav.market'
  | 'nav.prices'
  | 'nav.weather'
  | 'nav.guidance'
  | 'nav.admin'
  | 'nav.myProducts'
  | 'nav.profile'
  | 'nav.signIn'

type MenuEntry = {
  to: string
  label: LabelKey
  icon: NavItem['icon']
  /** Who sees it; everyone when left out */
  roles?: readonly Role[]
}

const HOME: MenuEntry = { to: '/', label: 'nav.home', icon: HomeIcon }

/** Header menu on PC (Final UI · PC · Home) */
const PC_MENU: readonly MenuEntry[] = [
  HOME,
  { to: '/farm', label: 'nav.myFarm', icon: SproutIcon, roles: FARM_ROLES },
  { to: '/shop', label: 'nav.myShop', icon: MarketIcon, roles: SHOP_ROLES },
  { to: '/market', label: 'nav.market', icon: MarketIcon, roles: MARKET_ROLES },
  { to: '/prices', label: 'nav.prices', icon: PricesIcon, roles: PRICE_ROLES },
  { to: '/weather', label: 'nav.weather', icon: HomeIcon, roles: WEATHER_ROLES },
  { to: '/guidance', label: 'nav.guidance', icon: GuidanceIcon, roles: GUIDANCE_ROLES },
  { to: '/my-products', label: 'nav.myProducts', icon: SproutIcon, roles: SHOP_ROLES },
  { to: '/admin', label: 'nav.admin', icon: AdminIcon, roles: ADMIN_ROLES },
]

/** Bottom menu on phone (docs/rules/ui-design.md): the first ones that fit the user's roles */
const PHONE_MENU: readonly MenuEntry[] = [
  { to: '/farm', label: 'nav.farm', icon: SproutIcon, roles: FARM_ROLES },
  { to: '/shop', label: 'nav.myShop', icon: MarketIcon, roles: SHOP_ROLES },
  { to: '/admin', label: 'nav.admin', icon: AdminIcon, roles: ADMIN_ROLES },
  { to: '/market', label: 'nav.market', icon: MarketIcon, roles: MARKET_ROLES },
  { to: '/prices', label: 'nav.prices', icon: PricesIcon, roles: PRICE_ROLES },
  { to: '/guidance', label: 'nav.guidance', icon: GuidanceIcon, roles: GUIDANCE_ROLES },
  { to: '/my-products', label: 'nav.myProducts', icon: SproutIcon, roles: SHOP_ROLES },
]

/** The phone bar holds 5: Home, up to 3 pages, and Profile */
const PHONE_PAGES = 3

const mayUse = (user: SessionUser | null) => (entry: MenuEntry) =>
  !entry.roles || hasAnyRole(user, entry.roles)

export function pcMenu(user: SessionUser | null): MenuEntry[] {
  return PC_MENU.filter(mayUse(user))
}

export function phoneMenu(status: SessionStatus, user: SessionUser | null): MenuEntry[] {
  const pages = PHONE_MENU.filter(mayUse(user)).slice(0, PHONE_PAGES)
  if (status === 'signedIn') {
    return [HOME, ...pages, { to: '/profile', label: 'nav.profile', icon: ProfileIcon }]
  }
  return [HOME, { to: '/sign-in', label: 'nav.signIn', icon: ProfileIcon }]
}
