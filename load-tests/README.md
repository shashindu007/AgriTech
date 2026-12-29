# Load test (ATC-104)

50 made-up people, 25 farmers and 25 buyers, use the app at the same time. The test fails when the
server misses a target. Targets and results: [docs/performance.md](../docs/performance.md).

| File | What it holds |
|---|---|
| `targets.js` | The targets: how many people, how fast, how many may fail |
| `pilot-load.js` | The test: what a farmer does, what a buyer does, and how long |
| `pages.js` | What the website asks the server for on each page. Update it when a page changes |
| `people.js` | Signing in, arriving, reading a page |
| `report.js` | Writes the result as a table |
| `seed.sql` | Made-up data: people, farms, listings, prices |

## Run it on GitHub

Actions > Load test > Run workflow. The tables are on the page of the run: the server, and the first page on a slow
phone (`frontend/scripts/measure-first-page.js`). The file `load-test` of the run also
holds `postgres.log`, with every query slower than 100 ms and how PostgreSQL ran it.

## Run it on a computer

Only with Docker and at least 16 GB of memory. The commands are in
[load-test.yml](../.github/workflows/load-test.yml), in the same order.

**Never run it against a real server.** `seed.sql` stops when the database has users that it did not make.
