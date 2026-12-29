/**
 * A value that is made when it is first needed, and then kept. For what is slow to make: the first
 * `Intl` format takes a slow phone 0.3 seconds, and the first page must not wait for it (ATC-104).
 */
export function once<Value>(make: () => Value): () => Value {
  let made: { value: Value } | undefined
  return () => (made ??= { value: make() }).value
}
