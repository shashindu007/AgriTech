package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.util.List;

import lk.agritech.connect.crops.HarvestsApi;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.ListingRow;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.UnitRules;
import lk.agritech.connect.shared.security.BlockedAccounts;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes sold produce from a listing, so the same produce is never sold twice (ATC-061),
 * and puts it back when the order is cancelled (ATC-074). Accepting an offer (ATC-066)
 * and cancelling must use this and never change the quantity themselves.
 */
@Service
public class ListingStockService {

	/** Quantities are {@code numeric(12,3)}: the database rounds anything smaller. */
	private static final int MAX_DECIMALS = 3;

	private final ListingQueries listings;

	private final HarvestsApi harvests;

	private final BlockedAccounts accounts;

	ListingStockService(ListingQueries listings, HarvestsApi harvests, BlockedAccounts accounts) {
		this.listings = listings;
		this.harvests = harvests;
		this.accounts = accounts;
	}

	/**
	 * Takes a quantity from the farmer's listing. The listing row is locked first, so two
	 * sales at the same moment wait for each other and the second one sees what is really
	 * left. A listing with nothing left becomes sold out.
	 * <p>
	 * It only works inside the transaction that accepts the offer and saves the order
	 * (MANDATORY): when that fails, the quantity is back.
	 * @param quantity above 0, in the unit of the listing, with up to 3 decimals; pieces
	 * are whole
	 * @throws NotFoundException when the listing is not this farmer's (404)
	 * @throws InvalidInputException when the quantity does not fit the unit (400)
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
		checkFitsUnit(quantity, listing.unitKind());
		if (quantity.compareTo(listing.quantityAvailable()) > 0) {
			throw new ConflictException("Only " + listing.quantityAvailable().stripTrailingZeros().toPlainString() + " "
					+ listing.unit().nameEn() + " of this listing is left.");
		}
		this.listings.sell(listingId, quantity);
	}

	/**
	 * Gives back what a cancelled order had taken with {@link #sell}. A sold out listing
	 * is for sale again. An ended one stays ended, and its harvest gets the quantity, as
	 * when a listing is closed, so the farmer can list it again.
	 * <p>
	 * It only works inside the transaction that cancels the order (MANDATORY).
	 * @param quantity the whole quantity of the order
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void putBack(long listingId, long farmerId, BigDecimal quantity) {
		ListingRow listing = this.listings.findForUpdate(listingId, farmerId)
			.orElseThrow(() -> new NotFoundException("Listing"));
		ListingStatus status = listing.status();
		if (status == ListingStatus.SOLD_OUT) {
			status = canBeForSale(listing, farmerId) ? ListingStatus.ACTIVE : ListingStatus.PAUSED;
		}
		else if (status.isEnded() && listing.kind() == ListingKind.HARVESTED) {
			this.harvests.release(listing.harvestId(), quantity);
		}
		this.listings.putBack(listingId, quantity, status);
	}

	/**
	 * The farmer cannot publish planned produce after its ready date or its crop is over
	 * (ATC-056), so it does not go on sale by itself either. They decide first. Nothing
	 * of a suspended farmer goes on sale (ATC-092).
	 */
	private boolean canBeForSale(ListingRow listing, long farmerId) {
		if (this.accounts.isBlocked(farmerId)) {
			return false;
		}
		return listing.kind() == ListingKind.HARVESTED || (!ListingService.isPast(listing.readyDate())
				&& this.harvests.findGrowingCrop(listing.cropCycleId(), farmerId).isPresent());
	}

	private static void checkFitsUnit(BigDecimal quantity, String unitKind) {
		if (!UnitRules.quantityFits(quantity, unitKind)) {
			throw new InvalidInputException(List.of(new InvalidField("quantity", ListingService.WHOLE_PIECES)));
		}
		if (quantity.stripTrailingZeros().scale() > MAX_DECIMALS) {
			throw new InvalidInputException(
					List.of(new InvalidField("quantity", "Enter a number with up to 3 decimals.")));
		}
	}

}
