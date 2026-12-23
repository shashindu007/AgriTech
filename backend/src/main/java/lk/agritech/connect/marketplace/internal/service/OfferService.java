package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.marketplace.events.OfferSubmitted;
import lk.agritech.connect.marketplace.internal.domain.OfferRules;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.ListingForOffer;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.NewOffer;
import lk.agritech.connect.marketplace.internal.web.dto.CreateOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.OfferResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.UnitRules;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The offers of buyers on produce listings (ATC-063). */
@Service
public class OfferService {

	private final OfferQueries offers;

	private final ApplicationEventPublisher events;

	OfferService(OfferQueries offers, ApplicationEventPublisher events) {
		this.offers = offers;
		this.events = events;
	}

	/**
	 * Saves a new offer with its first version, and tells the other modules, all in one
	 * transaction. It keeps no produce for the buyer: that happens only when the farmer
	 * accepts the offer (ATC-066).
	 * @throws NotFoundException when the listing is not for sale (404)
	 * @throws InvalidInputException when a value does not fit (400)
	 * @throws ConflictException when less than this quantity is left (409)
	 * @throws ApiException when it is the buyer's own listing, or the buyer already has
	 * an open offer on it (409)
	 */
	@Transactional
	public OfferResponse submit(long listingId, long buyerId, CreateOfferRequest request) {
		ListingForOffer listing = this.offers.findListing(listingId)
			.orElseThrow(() -> new NotFoundException("Listing"));
		if (listing.farmerId() == buyerId) {
			throw new ApiException(ErrorCode.OWN_LISTING, "This is your own listing, so you cannot make an offer.");
		}
		BigDecimal total = OfferRules.total(request.pricePerUnit(), request.quantity());
		check(request, listing, total);
		Instant expiresAt = OfferRules.endOf(request.lastDay());
		this.offers.expireOld(listingId, buyerId);
		long offerId = this.offers
			.insert(new NewOffer(listingId, buyerId, request.pricePerUnit(), request.quantity(), total, expiresAt,
					request.notes()))
			.orElseThrow(() -> new ApiException(ErrorCode.OFFER_EXISTS,
					"You already have an open offer on this listing. Wait for the farmer's answer."));
		this.events.publishEvent(new OfferSubmitted(offerId, listingId, listing.farmerId(), buyerId));
		return new OfferResponse(offerId, listingId, request.pricePerUnit(), request.quantity(), listing.unit(), total,
				expiresAt, request.notes(), OfferStatus.PENDING);
	}

	private static void check(CreateOfferRequest request, ListingForOffer listing, BigDecimal total) {
		List<InvalidField> errors = new ArrayList<>();
		BigDecimal minimum = listing.minOrderQuantity();
		if (!UnitRules.quantityFits(request.quantity(), listing.unitKind())) {
			errors.add(new InvalidField("quantity", "Enter a whole number of pieces."));
		}
		else if (minimum != null && request.quantity().compareTo(minimum) < 0) {
			errors.add(new InvalidField("quantity",
					"The smallest quantity for this listing is " + amount(minimum, listing) + "."));
		}
		if (!OfferRules.totalFits(total)) {
			errors.add(new InvalidField("pricePerUnit",
					"The total is too small or too large. Check the price and the quantity."));
		}
		if (!OfferRules.lastDayFits(request.lastDay(), Instant.now())) {
			errors.add(new InvalidField("lastDay",
					"Choose a day from today to " + OfferRules.MAX_DAYS + " days from now."));
		}
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
		if (request.quantity().compareTo(listing.quantityAvailable()) > 0) {
			throw new ConflictException(
					"Only " + amount(listing.quantityAvailable(), listing) + " is left. Lower the quantity.");
		}
	}

	private static String amount(BigDecimal quantity, ListingForOffer listing) {
		return quantity.stripTrailingZeros().toPlainString() + " " + listing.unit().nameEn();
	}

}
