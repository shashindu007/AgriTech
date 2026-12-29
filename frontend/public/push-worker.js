// Shows push messages when the website is closed, and opens the page of the news (ATC-088). The
// message comes from PushDeliveryService of the backend: { id, title, body, link }.
//
// It has no "fetch" part and saves nothing, so it can never show an old version of the website.

self.addEventListener('push', (event) => {
  // Browsers want a message on the screen for every push, also when we could not read it
  const news = event.data ? event.data.json() : {}
  event.waitUntil(
    self.registration.showNotification(news.title ?? 'AgriTech Connect', {
      body: news.body ?? undefined,
      icon: '/icon-192.png',
      // The same news again takes the place of the first one
      tag: news.id ? `news-${news.id}` : undefined,
      data: { link: news.link },
    }),
  )
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  event.waitUntil(openPage(event.notification.data?.link))
})

/** Never loads another page in an open tab: the user may be filling in a form there. */
async function openPage(link) {
  const page = new URL(link ?? '/', self.location.origin)
  // Only our own website, whatever the message says
  const address = page.origin === self.location.origin ? page.href : self.location.origin
  const tabs = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
  const open = tabs.find((tab) => tab.url === address)
  return open ? open.focus() : self.clients.openWindow(address)
}
