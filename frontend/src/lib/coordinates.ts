// A place that somebody typed or picked on a map: the plot of a farmer (ATC-011) and the shop of a
// dealer (ATC-077).

/** A plain number such as 2, 2.5 or .5: digits with at most one decimal point. */
export const NUMBER_PATTERN = /^(\d+\.?\d*|\.\d+)$/

/** A box around Sri Lanka and its islands, the same as on the server (SriLanka) */
const SRI_LANKA = {
  latitude: { min: 5.8, max: 9.95, problem: 'latitudeRange' },
  longitude: { min: 79.4, max: 82, problem: 'longitudeRange' },
} as const

export type CoordinateProblem = 'latitudeRange' | 'longitudeRange' | 'locationIncomplete'

/**
 * The problem with one coordinate as typed. No place at all is fine, but one coordinate needs the
 * other one too.
 */
export function coordinateProblem(
  which: keyof typeof SRI_LANKA,
  text: string,
  other: string,
): CoordinateProblem | undefined {
  const value = text.trim()
  if (value === '') {
    return other.trim() === '' ? undefined : 'locationIncomplete'
  }
  const { min, max, problem } = SRI_LANKA[which]
  return NUMBER_PATTERN.test(value) && Number(value) >= min && Number(value) <= max
    ? undefined
    : problem
}

/** The point as typed, or undefined while it is not yet a place in Sri Lanka. */
export function pointOf(
  latitude: string,
  longitude: string,
): { lat: number; lng: number } | undefined {
  const complete =
    latitude.trim() !== '' &&
    longitude.trim() !== '' &&
    !coordinateProblem('latitude', latitude, longitude) &&
    !coordinateProblem('longitude', longitude, latitude)
  return complete ? { lat: Number(latitude), lng: Number(longitude) } : undefined
}
