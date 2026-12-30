# Notifications

Owner: Winuka. Stories ATC-085 to ATC-089. The bell in the header shows the unread count,
`/notifications` shows the list, and `/notifications/settings` is where users choose what they want.

## Send one from your module

```java
notificationsApi.send(new NewNotification(sellerId, NotificationType.OFFER_UPDATE,
        Map.of("result", "ACCEPTED"), "/market/offers/" + offerId, "offer:" + offerId + ":accepted"));
```

- Call it **inside the transaction of the change**. When the change is undone, the notification is
  too. Without a transaction it throws an exception.
- `link` is the page of the website with the related record.
- `eventKey` says what happened. The same user gets the same key only once, so a job can run again.
- `params` are values for the text. Never put a phone number, an address or a farm location there.

`send` answers with a `SendResult`: `SENT`, `ALREADY_SENT` or `SWITCHED_OFF`. Most callers ignore it.

The server saves no text. `features/notifications/components/notificationText.ts` makes it from the
type and params, in the user's language, with the texts of `notifications.json` (en, si, ta).

## What users can switch off

Everything is on until the user switches it off (ATC-086). `NotificationService.send` checks this, so
no other module has to. `notification_preferences` has a row only for a type that the user chose.

- `VERIFICATION_RESULT` and `MODERATION` are always on, because they are about the user's own account.
  `PreferenceRules` decides this. A new type can be switched off unless you add it there.
- `components/preferenceGroups.ts` says which types are on the settings page, and for which role. A type
  that nothing sends yet is not there: a switch that does nothing would confuse people.
- Officers have one more type, `GUIDANCE_REVIEW`. With it off, an officer still sees in "My advice" what was
  published or sent back.
- `GET` and `PUT /api/notifications/preferences`. `PUT` changes only the types in the request.
- Each type also has a choice for email and for push, see below.

## Emails

An email is a copy of a notification in the app (ATC-087). No module has to do anything for it: `send`
does it all.

- **Off until the user switches it on**, for each type. A type that is off in the app sends no email.
  `VERIFICATION_RESULT` and `MODERATION` are always in the app, but their emails are a choice too.
- `PUT /api/notifications/preferences` without `email` leaves the choice for email as it is.
- The words are in `news_en.properties` and `news_si.properties`, which push messages use too. Tamil gets English for now. A new
  type or `result` needs a line in both.
- **Only our own words.** Nobody checks an address at registration, so an email can reach a stranger. It never
  has a name, a reason, a price, an address, a phone number, or anything that a user typed. A reminder says
  only the kind of work ("Watering"), not its title.

- **At most 10 emails for one user in 24 hours** (`DeliveryRules.MOST_PER_DAY`). The rest is only in the app,
  and its row says `SKIPPED` with `DailyLimit`.

**How it leaves the app**

1. `send` saves a row in `notification_deliveries`, in the transaction of the change. When the change is
   undone, there is no email.
2. `EmailDeliveryJob` runs every minute, only where `JOBS_ENABLED=true`. `DeliveryRunner` takes one row at a
   time, so two servers never send the same one, and talks to the email server without a transaction.
3. When the email server refuses, it tries again after 1, 5, 30 and 120 minutes. After 5 tries it stops.
   After 3 failures in a row the run ends, because then the server has the problem.

| `status` | Meaning |
|----------|---------|
| `WAITING` | Will be sent at `next_attempt_at` |
| `SENT` | The email server took it |
| `FAILED` | 5 tries, none worked. `last_error` is the kind of problem |
| `SKIPPED` | The user switched it off, the account is not active, the news is older than one day, or the user got enough emails today (`DailyLimit`) |

When the app stops between sending and saving `SENT`, the email goes out twice. It is never lost. The log
has the ID of the row and the kind of problem, never the address or the text.

To see what did not work in the last week:

```sql
SELECT channel, status, last_error, count(*) FROM notification_deliveries
WHERE created_at > now() - interval '7 days' GROUP BY channel, status, last_error;
```

**How a user stops them**

- On the settings page, or with the link in every email. It opens `/unsubscribe#code=...`, which works
  without signing in: one button stops all emails. The app stays as it is.
- Mail programs show their own button, because of the headers `List-Unsubscribe` and
  `List-Unsubscribe-Post` (RFC 8058). They call `POST /api/notifications/unsubscribe?code=`.
- Each user has one random code (`email_unsubscribe_codes`). All it can do is switch emails off. Opening
  the link changes nothing, because some mail programs open every link to check it.

**On a laptop** every email shows in Mailpit at http://localhost:8025 ([accounts.md](accounts.md#emails)).

**Not done yet:** the app does not check that an email address belongs to the user. Somebody who made a
typing mistake sends their news to a stranger, who can stop it with the link.

## Push messages

A message on the phone or computer, also when the website is closed (ATC-088). Like an email it is a copy of
a notification in the app, and `send` does it all. The decision is in [ADR-009](adr/0009-web-push.md).

- **Nothing arrives until the user turns on a device** in `/notifications/settings`. The browser asks for
  permission only after that tap. Then every type is on, and the user can switch each one off. A type that
  is off in the app sends no push message.
- `PUT /api/notifications/preferences` without `push` leaves the choice for push as it is.
- **Everybody near a locked phone can read it.** So it has the same words as an email
  (`NotificationWords`): what happened and the crop, never a name, a reason, a price or anything a user typed.
- **Signing out turns it off** in that browser (`app/pushAtSignOut.ts`), because many families share a
  phone. The same happens when the session ends by itself, or when someone else signs in.

**How it leaves the app**

It uses the same rows, tries and waiting times as an email (`DeliveryRunner`), with the channel `PUSH`:

1. `send` saves one row, only when the user has a browser. `PushDeliveryJob` runs every minute, only where
   `JOBS_ENABLED=true`.
2. It encrypts the message for each browser (RFC 8291) and hands it to the push service of that browser.
3. `404` or `410` means that the browser is gone: we delete it. When one browser took the message, the row
   is `SENT`. When all of them had a problem, it is tried again.
4. It is `SKIPPED` when the user read the news in the app already, switched it off, has no browser any more,
   or when the news is older than one day.

`public/push-worker.js` shows the message. A second try takes the place of the first one, so nobody sees the
same news twice. A tap opens the page of the news, only on our own website. The worker keeps no files, so
it can never show an old version of the website.

| Endpoint | What it does |
|----------|--------------|
| `GET /api/notifications/push-key` | Our public key. `null` when this server has no keys: then the website does not offer push |
| `POST /api/notifications/push-subscriptions` | Saves this browser. The body is `PushSubscription.toJSON()` as it is |
| `DELETE /api/notifications/push-subscriptions` | Forgets this browser. The body has the `endpoint` |

- Everybody handles only their own browsers. When somebody else signs in and switches push on in the
  same browser, it belongs to them.
- At most 10 browsers for each user. One more takes the place of the oldest. The settings page tells the
  server again about a browser that is on, so one that was dropped comes back.
- The `endpoint` is an address that our server calls. That is why only the push services of Google,
  Mozilla, Apple and Microsoft are allowed (`PushRules`), and why `PushClient` never follows a redirect.
- The `endpoint` is also a secret: it is never in a log, in an answer or in a web address.
- **iPhone and iPad:** push works only after the user adds the website to the home screen. The settings page
  says how. `public/manifest.json` and the icons are for that.
- **Keys:** `node infra/docker/make-push-keys.mjs` prints a pair for the `.env`. With keys that are not a
  pair the server does not start, because every browser that subscribes with them would be lost. After
  new keys a browser gets messages again when its user opens the settings page.

**On a laptop:** put a pair of keys in `infra/docker/.env`, start the app with Docker and open it on
`localhost`. Browsers allow push only there or with `https`.

## What is connected

| Type | Sent by | State |
|------|---------|-------|
| `CROP_REMINDER` | crops, `DueReminderJob`, every 15 minutes | works |
| `VERIFICATION_RESULT` | notifications, listens to `VerificationDecided` and `VerificationRemoved` of accounts | works |
| `WEATHER_ALERT` | weather, `WeatherAlertJob`, every hour | works (ATC-038), see [weather.md](weather.md) |
| `OFFER_UPDATE` | marketplace, `MarketplaceNotificationListener` | works (ATC-069) |
| `ORDER_STATUS` | marketplace, `MarketplaceNotificationListener`; inputshop, `InputOrderNotificationListener` | works (ATC-070, ATC-083) |
| `MODERATION` | admin, `ModerationNotifier`; inputshop, `ProductReviewService` | works (ATC-092, ATC-084) |
| `GUIDANCE_REVIEW` | guidance, `GuidanceNotifier`, to the officer who wrote the advice | works (ATC-041) |
| `PRICE_ALERT` | prices, `PriceAlertCheckService` ([price-alerts.md](price-alerts.md)) | works (ATC-052) |

When you add a new type, add a text with your params to `notificationText.ts`, and add the type to
`preferenceGroups.ts` with a name in `notifications.json` (`settings.type`). The reminder and weather jobs
run only where `JOBS_ENABLED=true`.

Accounts cannot call `NotificationsApi`, because notifications depends on accounts. That is why it
publishes an event instead.

## Reminders of farm work

`DueReminderJob` runs every 15 minutes in Sri Lanka time (ATC-089). Times are saved in UTC.

- Each reminder is sent in its own transaction. When one fails, the others are still sent, and the job
  is tried again two times. It sends only what was not sent before.
- `farm_reminders` keeps what happened: `notified_due_at` is the time that was announced, `notified_at`
  is when, and `notify_result` is `SENT` or `SWITCHED_OFF`. When the farmer moves the work, `due_at` is
  different from `notified_due_at`, so the new time is announced too.
- Work that was due while reminders were switched off is not announced later.
- After a break of the server of more than one day, older work is not announced. It is marked as late.

`ReminderResponse.notice` tells the farmer what will happen or did happen. It is empty when we do not
know, for example for reminders from before ATC-089.

## Offers and orders

The marketplace services publish events, and `MarketplaceNotificationListener` in the same module sends
the notifications, inside the transaction of the change. `params.result` says what happened, and
`cropEn`, `cropSi` and `cropTa` name the crop. We never say who the other side is.

| `result` | Who hears it | Opens |
|----------|--------------|-------|
| `SUBMITTED`, `UPDATED`, `WITHDRAWN` | Farmer | The offers on the listing |
| `ACCEPTED` | Buyer | The new order |
| `REJECTED` | Buyer | My offers, rejected |
| `ENDED` | Buyer: the seller was suspended, we only say it is not for sale | My offers, rejected |
| `ENDS_TODAY_FARMER`, `ENDS_TODAY_BUYER` | Both, in the morning of the last day | The offers on the listing, or My offers |
| `AWAITING_CONFIRMATION` | Buyer: the farmer suggested a collection date | The order |
| `READY_FOR_COLLECTION` | Farmer: the buyer confirmed the date | The order |
| `FINAL_QUANTITY`, `COMPLETED`, `CANCELLED` | The side that did not do it | The order |

A new `result` also needs a text in `notificationText.ts` and `notifications.json`.
