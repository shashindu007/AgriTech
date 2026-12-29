# Notifications

Owner: Winuka. Stories ATC-085, ATC-086 and ATC-089. The bell in the header shows the unread count,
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
- Officers have one switch, `GUIDANCE_REVIEW`. With it off, an officer still sees in "My advice" what was
  published or sent back.
- `GET` and `PUT /api/notifications/preferences`. `PUT` changes only the types in the request.
- Only in the app for now. Email and push come with Release 2.

## What is connected

| Type | Sent by | State |
|------|---------|-------|
| `CROP_REMINDER` | crops, `DueReminderJob`, every 15 minutes | works |
| `VERIFICATION_RESULT` | notifications, listens to `VerificationDecided` and `VerificationRemoved` of accounts | works |
| `WEATHER_ALERT` | weather, `WeatherAlertJob`, every hour | works (ATC-038), see [weather.md](weather.md) |
| `OFFER_UPDATE` | marketplace, `MarketplaceNotificationListener` | works (ATC-069) |
| `ORDER_STATUS` | marketplace, `MarketplaceNotificationListener` | works (ATC-070) |
| `MODERATION` | admin, `ModerationNotifier` | works (ATC-092) |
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
