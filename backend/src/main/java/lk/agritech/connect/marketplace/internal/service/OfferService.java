package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import lk.agritech.connect.marketplace.events.OfferSubmitted;
import lk.agritech.connect.marketplace.events.OfferUpdated;
import lk.agritech.connect.marketplace.events.OfferWithdrawn;
import lk.agritech.connect.marketplace.internal.domain.OfferRules;
import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.ListingForOffer;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.MyOfferRow;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.NewOffer;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.OfferRow;
import lk.agritech.connect.marketplace.internal.web.dto.ChangeOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.CreateOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.MyOfferResponse;
import lk.agritech.connect.marketplace.internal.web.dto.MyOffersResponse;
import lk.agritech.connect.marketplace.internal.web.dto.MyOffersResponse.StatusCount;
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

/** The offers of buyers on produce listings (ATC-063, ATC-064, ATC-073). */
@Service
public class OfferService {

	private final OfferQueries offers;

	private final ApplicationEventPublisher events;

	private final MarketplaceAuditTrail audit;

	OfferService(OfferQueries offers, ApplicationEventPublisher events, MarketplaceAuditTrail audit) {
		this.offers = offers;
		this.events = events;
		this.audit = audit;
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
		this.audit.offersExpired(this.offers.expireOld(listingId, buyerId));
		NewOffer offer = new NewOffer(listingId, buyerId, request.pricePerUnit(), request.quantity(), total, expiresAt,
				request.notes());
		long offerId = this.offers.insert(offer)
			.orElseThrow(() -> new ApiException(ErrorCode.OFFER_EXISTS,
					"You already have an open offer on this listing. Change or withdraw that one."));
		this.audit.offerSent(offerId, offer);
		this.events.publishEvent(new OfferSubmitted(offerId, listingId, listing.farmerId(), buyerId));
		return new OfferResponse(offerId, listingId, request.pricePerUnit(), request.quantity(), listing.unit(), total,
				expiresAt, request.notes(), OfferStatus.PENDING, 1);
	}

	/** The buyer's open offer on a listing: one or none. */
	@Transactional(readOnly = true)
	public List<OfferResponse> findOpen(long listingId, long buyerId) {
		return this.offers.findOpen(listingId, buyerId).map(OfferService::toResponse).stream().toList();
	}

	/**
	 * One page of the buyer's offers in a status, and how many there are in every status.
	 */
	@Transactional(readOnly = true)
	public MyOffersResponse findMine(long buyerId, OfferStatus status, int page, int size) {
		Map<OfferStatus, Long> counts = this.offers.countMine(buyerId);
		long totalItems = counts.getOrDefault(status, 0L);
		List<MyOfferResponse> items = this.offers.findMine(buyerId, status, size, (long) page * size)
			.stream()
			.map(OfferService::toMyOffer)
			.toList();
		return new MyOffersResponse(items, page, size, totalItems, (int) ((totalItems + size - 1) / size),
				Arrays.stream(OfferStatus.values())
					.map((each) -> new StatusCount(each, counts.getOrDefault(each, 0L)))
					.toList());
	}

	/**
	 * Changes an open offer, with the same checks as a new one. The old values stay in
	 * the record as an earlier version, and the other modules hear about it. When nothing
	 * is different, nothing is saved and nobody is told.
	 * @throws NotFoundException when it is not this buyer's offer, or the listing is not
	 * for sale (404)
	 * @throws InvalidInputException when a value does not fit (400)
	 * @throws ConflictException when less than this quantity is left (409)
	 * @throws ApiException when the offer is not open any more, or was changed after the
	 * buyer opened the form (409)
	 */
	@Transactional
	public OfferResponse change(long offerId, long buyerId, ChangeOfferRequest change) {
		long listingId = findOwnOpen(offerId, buyerId).listingId();
		// The listing is locked before the offer, as when the farmer accepts an offer
		Optional<ListingForOffer> lockedListing = this.offers.findListing(listingId);
		// Read again: the offer may have changed while this waited for the listing
		OfferRow offer = this.offers.lock(offerId, buyerId);
		if (!offer.open()) {
			throw closed();
		}
		if (offer.revisionNo() != change.revisionNo()) {
			throw new ApiException(ErrorCode.OFFER_CHANGED,
					"This offer was changed in the meantime. Look at it again, then try again.");
		}
		ListingForOffer listing = lockedListing.orElseThrow(() -> new NotFoundException("Listing"));
		CreateOfferRequest request = change.values();
		BigDecimal total = OfferRules.total(request.pricePerUnit(), request.quantity());
		check(request, listing, total);
		Instant expiresAt = OfferRules.endOf(request.lastDay());
		if (isSame(offer, request, expiresAt)) {
			return toResponse(offer);
		}
		NewOffer changed = new NewOffer(listingId, buyerId, request.pricePerUnit(), request.quantity(), total,
				expiresAt, request.notes());
		if (!this.offers.change(offerId, changed)) {
			throw closed();
		}
		this.audit.offerChanged(offer, changed);
		this.events
			.publishEvent(new OfferUpdated(offerId, listingId, offer.farmerId(), buyerId, offer.revisionNo() + 1));
		return new OfferResponse(offerId, listingId, request.pricePerUnit(), request.quantity(), offer.unit(), total,
				expiresAt, request.notes(), OfferStatus.PENDING, offer.revisionNo() + 1);
	}

	/**
	 * Takes back an open offer, so the farmer cannot accept it any more, and tells the
	 * other modules. It works also when the listing is not for sale now.
	 * @throws NotFoundException when it is not this buyer's offer (404)
	 * @throws ApiException when the offer is not open any more (409)
	 */
	@Transactional
	public OfferResponse withdraw(long offerId, long buyerId) {
		OfferRow offer = findOwnOpen(offerId, buyerId);
		if (!this.offers.withdraw(offerId)) {
			throw closed();
		}
		this.audit.offerWithdrawn(offerId, buyerId);
		this.events.publishEvent(new OfferWithdrawn(offerId, offer.listingId(), offer.farmerId(), buyerId));
		// Read again: a change at the same moment may have been saved first
		return this.offers.find(offerId, buyerId).map(OfferService::toResponse).orElseThrow();
	}

	private OfferRow findOwnOpen(long offerId, long buyerId) {
		OfferRow offer = this.offers.find(offerId, buyerId).orElseThrow(() -> new NotFoundException("Offer"));
		if (!offer.open()) {
			throw closed();
		}
		return offer;
	}

	private static ApiException closed() {
		return new ApiException(ErrorCode.OFFER_CLOSED,
				"This offer is not open any more, so it cannot be changed or withdrawn.");
	}

	private static boolean isSame(OfferRow offer, CreateOfferRequest request, Instant expiresAt) {
		return offer.pricePerUnit().compareTo(request.pricePerUnit()) == 0
				&& offer.quantity().compareTo(request.quantity()) == 0 && offer.expiresAt().equals(expiresAt)
				&& Objects.equals(offer.notes(), request.notes());
	}

	private static OfferResponse toResponse(OfferRow offer) {
		return new OfferResponse(offer.id(), offer.listingId(), offer.pricePerUnit(), offer.quantity(), offer.unit(),
				offer.totalValue(), offer.expiresAt(), offer.notes(), offer.status(), offer.revisionNo());
	}

	private static MyOfferResponse toMyOffer(MyOfferRow offer) {
		// An accepted offer goes on as an order, so no new one is suggested
		boolean canOfferAgain = offer.status() != OfferStatus.ACCEPTED && offer.listingForSale()
				&& !offer.hasOpenOffer();
		return new MyOfferResponse(offer.id(), offer.listingId(), offer.crop(), offer.variety(), offer.district(),
				offer.pricePerUnit(), offer.quantity(), offer.unit(), offer.totalValue(), offer.expiresAt(),
				offer.notes(), offer.status(), offer.endsSoon(), offer.listingForSale(), canOfferAgain);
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
