# Speed (ATC-104)

## Targets

Agreed on 28 December 2026.

| What | Target |
|---|---|
| Server | 95% of the requests under 300 ms, with 50 people at the same time. Under 1% may fail |
| Website | The first page can be used within 3 seconds on a slow 4G phone |

## Results

Measured on 29 December 2026 on a GitHub computer, not on our real server. Do it again on staging.

**Server**: 95% of all requests took under 36 ms, and none failed. Every address met the target. The slowest three:

| Request | 95% were faster than |
|---|---|
| Market search with words | 264 ms (173 to 264 ms in four runs) |
| Market list | 157 ms |
| Price list | 62 ms |

No index, query or cache was changed, because no number asked for it. Watch the market search: it compares the words with
every active listing (5,000 in the test), so it gets slower when there are more.

**Website**: the middle of 7 visits of a phone that never opened the website before.

| First page | Before, English | Now, English | Before, Sinhala | Now, Sinhala |
|---|---|---|---|---|
| Home, not signed in | 3.5 s | 1.8 s | 3.5 s | 1.9 s |
| My farm | 3.7 s | 2.3 s | 3.7 s | 2.5 s |
| Market | 4.0 s | 2.9 s | 4.1 s | **3.2 s, misses the target** |

The phone is made slow on purpose: 1.6 Mbit/s, 150 ms delay, and a processor 4 times slower than the computer.

## How the website stays fast

| Rule | How |
|---|---|
| A page is downloaded when somebody opens it | `lazyPage()` in `routes.ts` |
| A form or map behind a button is downloaded when it opens | `LazyPart`, `LazyMapView` |
| Only the language on the screen is downloaded | `i18n/index.ts` |
| What is slow to make waits until it is needed | `once()`, for example the date formats |
| The first download stays small | CI runs `npm run check:size`: at most 210 KB, compressed |

When a download fails, the user reads what to do and can try again. After a new version, an open tab may need a reload
for a page that it never opened.

**Do not add a long cache time for `/assets/*` on Cloudflare Pages.** For a file that does not exist, Cloudflare answers
with `index.html` and 200. A browser would keep that answer in place of the file. We tested this on a preview.

## Measure again

[load-tests/README.md](../load-tests/README.md) says how to start the test. It measures the server and the first page.

## Find a slow query

1. Run the load test and open `postgres.log` from the file `load-test` of the run.
2. Search for `duration:`. Each entry has the query and how PostgreSQL ran it.
3. Look for a `Seq Scan` on a big table, or many `Rows Removed by Filter`.
4. Change one thing, run the test again, and write both numbers here.

Never cache listings or quantities: a buyer could see produce that is already sold.
