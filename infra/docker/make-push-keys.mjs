// Makes a key pair for push messages (docs/adr/0009-web-push.md):
//
//   node infra/docker/make-push-keys.mjs
//
// Copy the two lines into the .env of ONE environment. The private key is a secret: keep it in the
// password manager, never in Git or chat. With a new pair, every browser has to subscribe again.
import { generateKeyPairSync } from 'node:crypto'

const { privateKey } = generateKeyPairSync('ec', { namedCurve: 'P-256' })
const { x, y, d } = privateKey.export({ format: 'jwk' })
const point = Buffer.concat([Buffer.from([4]), Buffer.from(x, 'base64url'), Buffer.from(y, 'base64url')])

console.log(`VAPID_PUBLIC_KEY=${point.toString('base64url')}`)
console.log(`VAPID_PRIVATE_KEY=${d}`)
