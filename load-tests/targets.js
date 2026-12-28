// The targets of ATC-104, agreed on 28 December 2026 (docs/performance.md).

/** People who use the app at the same time: half farmers, half buyers */
export const USERS = 50

/** 95 of 100 requests must be faster than this */
export const MOST_MS = 300

/** At most this part of the requests may fail */
export const MOST_FAILED = 0.01
