// Fails when the first page of the website gets too big for a slow phone (ATC-104,
// docs/performance.md). Run after the build: npm run check:size
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { gzipSync } from 'node:zlib'

/** What every visitor downloads before the first page shows, compressed, without fonts */
const MOST_KB = 210

const dist = process.argv[2] ?? 'dist'
const kilobytes = (file) => gzipSync(readFileSync(join(dist, file))).length / 1024

const page = readFileSync(join(dist, 'index.html'), 'utf8')
const files = [...page.matchAll(/(?:src|href)="\/(assets\/[^"]+\.(?:js|css))"/g)].map(
  ([, file]) => file,
)
// One language is downloaded too. Sinhala is the biggest.
const sinhala = readdirSync(join(dist, 'assets')).find((name) => /^si-.*\.js$/.test(name))

if (files.length === 0 || !sinhala) {
  throw new Error('The first files were not found. Did the build change their names?')
}

const sizes = [...files, `assets/${sinhala}`].map((file) => [file, kilobytes(file)])
sizes.forEach(([file, size]) => console.log(`${size.toFixed(0).padStart(5)} KB  ${file}`))

const total = sizes.reduce((sum, [, size]) => sum + size, 0)
console.log(`${total.toFixed(0).padStart(5)} KB  together, at most ${MOST_KB} KB`)
if (total > MOST_KB) {
  console.error('Too big. Open the new page with lazyPage() (docs/performance.md).')
  process.exitCode = 1
}
