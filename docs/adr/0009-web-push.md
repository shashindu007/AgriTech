# ADR-009: Push messages in the browser

- **Status:** Proposed
- **Date:** 2026-12-29
- **Deciders:** Winuka, Kalshan, Gayash

## Context
Users should hear about important news when the website is closed (ATC-088). Browsers can do this without
an app store: the website asks for permission, the browser gives an address at its own push service, and our
server sends an encrypted message there. The standards are Web Push (RFC 8030), its encryption (RFC 8291)
and VAPID (RFC 8292), which proves with a key pair that a message is from us.

- It has to be free, and we have no spare time for a new service.
- The content goes through the servers of Google, Mozilla, Apple or Microsoft.
- Our server calls an address that a browser gave us. A wrong address could point into our own network.

## Decision
1. **Web Push with our own VAPID keys**, without another company in between.
2. **One key pair for each environment**, in the server `.env` (`VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`) and
   in the password manager. `infra/docker/make-push-keys.mjs` makes a pair. No key is ever in Git.
3. **Without keys the server starts and push is off.** With keys that are not a pair it does not start.
4. **No new library.** The JDK has the cryptography (ECDH, HKDF, AES-GCM, ECDSA), and Nimbus, which we
   already have for sign-in tokens, signs the VAPID token.
5. **Only known push services** may be saved: `fcm.googleapis.com`, `updates.push.services.mozilla.com`,
   `*.push.apple.com` and `*.notify.windows.com`, always with `https`.
6. **Two parts.** Part 1 (this story, now): keys, the table and the endpoints. Part 2: sending, the service
   worker, the question to the user and switching it off. Users see nothing until part 2 is done.

## Options considered
| Option | Pros | Cons |
|--------|------|------|
| **Own VAPID keys, JDK and Nimbus (chosen)** | Free; no new account or library; only standards | We write about 150 lines of encryption code in part 2, tested with the examples of RFC 8291 |
| The library `web-push` for Java | Less code | Brings Bouncy Castle and an own HTTP client; one more thing to keep up to date |
| Firebase Cloud Messaging | Also for a phone app later | A Google account and SDK on the website; user data at one more company |
| Only email | Already there (ATC-087) | Many farmers do not read email every day |

## Consequences
- **Easier:** part 2 can start at once, and `notification_deliveries` already does retries.
- **Harder:** a lost private key means that every user has to switch push on again. It belongs in the password
  manager on the day it is made.
- On an iPhone, push works only after the user adds the website to the home screen. The help text in part 2
  has to say so.
- A new browser with its own push service needs a line in `PushRules`.
- **To do:** the team accepts or changes this decision before part 2 starts.
