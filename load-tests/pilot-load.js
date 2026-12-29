// The pilot load (ATC-104): farmers and buyers use the app at the same time. It fails when a target
// is missed. How to run it: load-tests/README.md
import exec from 'k6/execution'
import http from 'k6/http'
import { arrive, dayFromToday, oneOf, read, signInAll } from './people.js'
import { Visitor } from './pages.js'
import { report } from './report.js'
import { MOST_FAILED, MOST_MS, USERS } from './targets.js'

const ADDRESS = __ENV.ADDRESS || 'http://localhost:3100'
const PASSWORD = __ENV.PASSWORD
const EACH = USERS / 2

/** What the result shows one by one. A name that is missing here is only in the total. */
const NAMES = [
  ...['Price list', 'Price list filtered', 'Price filters', 'Price trend'],
  ...['Guidance list', 'Guidance filters', 'Guidance article', 'Notifications', 'Unread count'],
  ...[
    'Reminders',
    'Weather alerts',
    'Orders',
    'Farms',
    'Plots',
    'Farm form lists',
    'Crops',
    'Crop costs',
  ],
  ...['Finished crops', 'Calendar', 'My listings', 'What can be listed'],
  ...['Market list', 'Market filters', 'Market search', 'Market filtered', 'One listing'],
  ...['My offer on it', 'Make an offer', 'My offers'],
]

const fastEnough = [`p(95)<${MOST_MS}`]

const group = (journey, startTime, duration, phase) => ({
  executor: 'constant-vus',
  vus: EACH,
  exec: journey,
  startTime,
  duration,
  gracefulStop: '10s',
  tags: { phase },
})

export const options = {
  scenarios: {
    // Java gets fast only after some use. A server that runs for days is always warm.
    farmersWarmUp: group('farmer', '0s', '60s', 'warm-up'),
    buyersWarmUp: group('buyer', '0s', '60s', 'warm-up'),
    farmers: group('farmer', '75s', '3m', 'pilot'),
    buyers: group('buyer', '75s', '3m', 'pilot'),
  },
  thresholds: {
    'http_req_duration{phase:pilot}': fastEnough,
    'http_req_failed{phase:pilot}': [`rate<${MOST_FAILED}`],
    ...Object.fromEntries(
      NAMES.map((name) => [`http_req_duration{phase:pilot,name:${name}}`, fastEnough]),
    ),
  },
  summaryTrendStats: ['count', 'med', 'p(95)', 'max'],
}

export function setup() {
  if (!PASSWORD) throw new Error('Set PASSWORD to the one that seed.sql got')
  const farmers = signInAll(ADDRESS, 'farmer', EACH, PASSWORD)
  const buyers = signInAll(ADDRESS, 'buyer', EACH, PASSWORD)
  const filters = http.get(`${ADDRESS}/api/prices/market-prices/filter-options`, {
    headers: { Authorization: `Bearer ${buyers[0]}` },
  })
  return {
    farmers,
    buyers,
    crops: filters.json('crops.#.id'),
    markets: filters.json('markets.#.id'),
  }
}

export function farmer({ farmers, crops, markets }) {
  const me = new Visitor(ADDRESS, farmers[__VU % farmers.length])
  const steps = [
    () => me.farmerHome(),
    () => me.farm(),
    () => me.crops(),
    () => me.calendar(dayFromToday(-15), dayFromToday(30)),
    () => me.ownListings(),
    () => me.prices(oneOf(crops), oneOf(markets)),
    () => me.guidance(),
    () => me.notifications(),
  ]
  walk(steps)
}

export function buyer({ buyers, crops, markets }) {
  const me = new Visitor(ADDRESS, buyers[__VU % buyers.length])
  let seen = []
  const steps = [
    () => me.buyerHome(),
    () => (seen = me.market()),
    // English, a typing mistake, and Sinhala
    () => (seen = seen.concat(me.searchMarket(oneOf(['beans', 'tomatto', 'carot', 'බෝංචි'])))),
    () => me.filterMarket(oneOf(crops), 1 + Math.floor(Math.random() * 25)),
    () => seen.length > 0 && me.listing(oneOf(seen).id),
    // Not every visit ends with an offer
    () => seen.length > 0 && Math.random() < 0.3 && me.makeOffer(oneOf(seen).id, dayFromToday(3)),
    () => me.myOffers(),
    () => me.prices(oneOf(crops), oneOf(markets)),
  ]
  walk(steps)
}

function walk(steps) {
  // Not __ITER: that one goes on counting from the warm-up
  if (exec.vu.iterationInScenario === 0) arrive()
  steps.forEach((step) => {
    step()
    read()
  })
}

export const handleSummary = (data) => report(data, NAMES)
