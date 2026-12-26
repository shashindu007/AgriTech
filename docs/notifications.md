# Notifications

Owner: Winuka. Story ATC-085. The bell in the header shows the unread count, `/notifications` shows
the list.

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

The server saves no text. `features/notifications/components/notificationText.ts` makes it from the
type and params, in the user's language, with the texts of `notifications.json` (en, si, ta).

## What is connected

| Type | Sent by | State |
|------|---------|-------|
| `CROP_REMINDER` | crops, `DueReminderJob`, every 15 minutes | works |
| `VERIFICATION_RESULT` | notifications, listens to `VerificationDecided` and `VerificationRemoved` of accounts | works |
| `WEATHER_ALERT` | weather | to connect in ATC-038 |
| `OFFER_UPDATE`, `ORDER_STATUS` | marketplace | to connect with offers and orders (ATC-069) |
| `PRICE_ALERT` | prices | to connect with price alerts |

The last four types have a general text now. Add a better one, with your params, when you connect
them. The reminder job runs only where `JOBS_ENABLED=true`.

Accounts cannot call `NotificationsApi`, because notifications depends on accounts. That is why it
publishes an event instead.
