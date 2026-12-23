package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;

import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.ListingRow;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes sold produce from a listing, so the same produce is never sold twice (ATC-061).
 * Accepting an offer (ATC-066) must use this and never change the quantity itself.
 */
@Service
public class ListingStockService {

	private final ListingQueries listings;

	ListingStockService(ListingQueries listings) {
		this.listings = listings;
	}

	/**
	 * Takes a quantity from the farmer's listing. The listing row is locked first, so two
	 * sales at the same moment wait for each other and the second one sees what is really
	 * left. A listing with nothing left becomes sold out.
	 * <p>
	 * It only works inside the transaction that accepts the offer and saves the order
	 * (MANDATORY): when that fails, the quantity is back.
	 * @param quantity above 0, in the unit of the listing
	 * @throws NotFoundException when the listing is not this farmer's (404)
	 * @throws ConflictException when the listing is not for sale or less than this
	 * quantity is left (409)
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void sell(long listingId, long farmerId, BigDecimal quantity) {
		if (quantity.signum() <= 0) {
			// Taking a negative quantity would add produce that does not exist
			throw new IllegalArgumentException("The quantity to sell must be above 0");
		}
		ListingRow listing = this.listings.findForUpdate(listingId, farmerId)
			.orElseThrow(() -> new NotFoundException("Listing"));
		if (!listing.status().canSell()) {
			throw new ConflictException("This listing is not for sale any more.");
		}
		if (quantity.compareTo(listing.quantityAvailable()) > 0) {
			throw new ConflictException("Only " + listing.quantityAvailable().stripTrailingZeros().toPlainString() + " "
					+ listing.unit().nameEn() + " of this listing is left.");
		}
		this.listings.sell(listingId, quantity);
	}

}
