import type { FoundListing } from '../api/queries'

/** The Report button of a listing: a keyboard user goes on from it when the form closes (ATC-062). */
export const reportButtonId = (listing: FoundListing) => `report-listing-${String(listing.id)}`
