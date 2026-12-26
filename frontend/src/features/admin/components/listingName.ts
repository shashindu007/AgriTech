import { nameIn } from '../../../lib/names'
import type { ReportedListing } from '../api/moderationQueries'

/** The crop with its variety, in the language of the screen */
export function listingName(listing: ReportedListing, language: string) {
  return [nameIn(listing.crop, language), nameIn(listing.variety, language)]
    .filter(Boolean)
    .join(' · ')
}
