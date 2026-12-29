// What the website asks the server for on each page. The names are what the result shows.
import http from 'k6/http'
import { check } from 'k6'
import { search } from './people.js'

const JSON_BODY = { 'Content-Type': 'application/json' }

/** Someone may offer twice on the same listing: the server then answers 409, which is right */
const OFFER_ANSWERS = http.expectedStatuses(201, 409)

/** The server as one signed-in person sees it */
export class Visitor {
  constructor(address, token) {
    this.address = address
    this.headers = { Authorization: `Bearer ${token}` }
  }

  /** Sends the requests of one page at the same time, as a browser does. Gives the answers. */
  open(requests) {
    const answers = http.batch(
      Object.entries(requests).map(([name, path]) => [
        'GET',
        this.address + path,
        null,
        { headers: this.headers, tags: { name } },
      ]),
    )
    answers.forEach((answer) => check(answer, { 'the page got its data': (r) => r.status === 200 }))
    return answers
  }

  // --- For everyone -------------------------------------------------------------------------

  prices(crop, market) {
    this.open({
      'Price list': '/api/prices/market-prices?page=0&size=20',
      'Price filters': '/api/prices/market-prices/filter-options',
    })
    this.open({
      'Price list filtered': `/api/prices/market-prices?page=0&size=20&cropId=${crop}&marketId=${market}`,
      'Price trend': `/api/prices/market-prices/trend?cropId=${crop}&marketId=${market}&priceType=WHOLESALE`,
    })
  }

  guidance() {
    const [list] = this.open({
      'Guidance list': '/api/guidance/articles?page=0&size=20&language=EN',
      'Guidance filters': '/api/guidance/articles/filter-options',
    })
    const first = list.json('items.0.id')
    if (first) this.open({ 'Guidance article': `/api/guidance/articles/${first}` })
  }

  notifications() {
    this.open({ Notifications: '/api/notifications/notifications?page=0' })
  }

  // --- For farmers --------------------------------------------------------------------------

  farmerHome() {
    this.open({
      'Price list': '/api/prices/market-prices?page=0&size=20',
      Reminders: '/api/crops/reminders?status=OPEN',
      'Weather alerts': '/api/weather/alerts',
      Orders: '/api/marketplace/orders?page=0',
      'Unread count': '/api/notifications/notifications/unread-count',
    })
  }

  farm() {
    this.open({
      Farms: '/api/farms/farms',
      Plots: '/api/farms/plots',
      'Farm form lists': '/api/farms/form-options',
    })
  }

  crops() {
    this.open({ Crops: '/api/crops/crop-cycles', 'Crop costs': '/api/finance/cycles' })
    this.open({ 'Finished crops': '/api/crops/crop-cycles/history' })
  }

  calendar(from, to) {
    this.open({ Calendar: `/api/crops/timeline?from=${from}&to=${to}` })
  }

  ownListings() {
    this.open({
      'My listings': '/api/marketplace/listings/mine',
      'What can be listed': '/api/marketplace/listings/sources',
    })
  }

  // --- For buyers ---------------------------------------------------------------------------

  buyerHome() {
    this.open({
      'Price list': '/api/prices/market-prices?page=0&size=20',
      Orders: '/api/marketplace/orders?page=0',
      'Unread count': '/api/notifications/notifications/unread-count',
    })
  }

  /** @returns the listings on the first page */
  market() {
    const [list] = this.open({
      'Market list': '/api/marketplace/listings?page=0',
      'Market filters': '/api/marketplace/listings/filter-options',
    })
    return list.json('items') ?? []
  }

  /** @returns the listings that were found */
  searchMarket(words) {
    const [found] = this.open({
      'Market search': `/api/marketplace/listings?${search({ q: words })}`,
    })
    return found.json('items') ?? []
  }

  filterMarket(crop, district) {
    const filter = search({ cropId: crop, districtId: district, sort: 'SOONEST' })
    this.open({ 'Market filtered': `/api/marketplace/listings?${filter}` })
  }

  listing(id) {
    this.open({
      'One listing': `/api/marketplace/listings/${id}`,
      'My offer on it': `/api/marketplace/listings/${id}/offers/mine`,
    })
  }

  makeOffer(id, lastDay) {
    const body = JSON.stringify({ pricePerUnit: 95, quantity: 5, lastDay })
    const answer = http.post(`${this.address}/api/marketplace/listings/${id}/offers`, body, {
      headers: { ...this.headers, ...JSON_BODY },
      tags: { name: 'Make an offer' },
      responseCallback: OFFER_ANSWERS,
    })
    check(answer, { 'the offer was answered': (r) => r.status === 201 || r.status === 409 })
  }

  myOffers() {
    this.open({ 'My offers': '/api/marketplace/offers/mine?status=PENDING&page=0' })
  }
}
