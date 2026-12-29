package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.crops.HarvestsApi;
import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.marketplace.events.OfferEnded;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingOptions;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.ListingRow;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries;
import lk.agritech.connect.marketplace.internal.repository.OfferQueries.EndedOffer;
import lk.agritech.connect.marketplace.internal.repository.OrderQueries;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;

import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Removing a listing for good (ATC-093). Made-up people and produce. */
class ListingModerationServiceTests {

	private static final long ADMIN = 1;

	private static final long SELLER = 2;

	private static final long LISTING = 30;

	private static final long HARVEST = 40;

	private static final TranslatedNames NAMES = new TranslatedNames("Test Beans", null, null);

	private final ListingQueries listings = mock();

	private final OfferQueries offers = mock();

	private final HarvestsApi harvests = mock();

	private final MarketplaceAuditTrail audit = mock();

	private final ApplicationEventPublisher events = mock();

	private final ListingModerationService service = new ListingModerationService(this.listings,
			mock(OrderQueries.class), this.offers, this.harvests, this.audit, this.events);

	@ParameterizedTest
	@EnumSource(names = { "ACTIVE", "PAUSED", "HIDDEN" })
	void whatIsNotSoldGoesBackToTheHarvest(ListingStatus status) {
		givenListing(ListingKind.HARVESTED, status, "12.5");

		this.service.remove(LISTING, ADMIN, "Not real");

		verify(this.listings).updateStatus(LISTING, ListingStatus.REMOVED);
		verify(this.harvests).release(HARVEST, new BigDecimal("12.5"));
		verify(this.audit).listingRemoved(LISTING, status, ADMIN, "Not real");
	}

	@Test
	void plannedProduceHasNoHarvestToGiveBackTo() {
		givenListing(ListingKind.PLANNED, ListingStatus.ACTIVE, "60");

		this.service.remove(LISTING, ADMIN, "Not real");

		verify(this.listings).updateStatus(LISTING, ListingStatus.REMOVED);
		verifyNoInteractions(this.harvests);
	}

	@Test
	void aSoldOutListingGivesNothingBack() {
		givenListing(ListingKind.HARVESTED, ListingStatus.SOLD_OUT, "0.000");

		this.service.remove(LISTING, ADMIN, "Not real");

		verify(this.listings).updateStatus(LISTING, ListingStatus.REMOVED);
		verifyNoInteractions(this.harvests);
	}

	@Test
	void everyBuyerWithAnOpenOfferIsTold() {
		givenListing(ListingKind.PLANNED, ListingStatus.ACTIVE, "60");
		given(this.offers.endOnListing(LISTING))
			.willReturn(List.of(new EndedOffer(50, LISTING, SELLER, 11), new EndedOffer(51, LISTING, SELLER, 12)));

		this.service.remove(LISTING, ADMIN, "Not real");

		verify(this.events).publishEvent(new OfferEnded(50, LISTING, 11));
		verify(this.events).publishEvent(new OfferEnded(51, LISTING, 12));
		// The same order as when an offer is accepted, or the two could wait forever
		InOrder order = inOrder(this.listings, this.offers);
		order.verify(this.listings).findForUpdate(LISTING, SELLER);
		order.verify(this.offers).endOnListing(LISTING);
	}

	@ParameterizedTest
	@EnumSource(names = { "DRAFT", "CLOSED", "REMOVED" })
	void aDraftOrAListingThatIsOverIsNotRemoved(ListingStatus status) {
		givenListing(ListingKind.HARVESTED, status, "60");

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.remove(LISTING, ADMIN, "Not real"))
			.withMessage(ListingModerationService.NOT_REMOVABLE);

		verify(this.listings, never()).updateStatus(anyLong(), any());
		verifyNoInteractions(this.harvests, this.offers, this.events, this.audit);
	}

	@Test
	void anUnknownListingIsNotFound() {
		given(this.listings.findForModeration(Set.of(LISTING))).willReturn(List.of());

		assertThatExceptionOfType(NotFoundException.class)
			.isThrownBy(() -> this.service.remove(LISTING, ADMIN, "Not real"));
	}

	private void givenListing(ListingKind kind, ListingStatus status, String left) {
		BigDecimal available = new BigDecimal(left);
		boolean harvested = kind == ListingKind.HARVESTED;
		given(this.listings.findForModeration(Set.of(LISTING))).willReturn(List.of(new ModeratedListing(LISTING, SELLER,
				NAMES, null, NAMES, available, NAMES, null, status.name(), List.of())));
		given(this.listings.findForUpdate(LISTING, SELLER))
			.willReturn(Optional.of(new ListingRow(LISTING, kind, harvested ? HARVEST : null, harvested ? null : 41L, 3,
					NAMES, null, null, new BigDecimal("60"), available, (short) 5, "WEIGHT", NAMES,
					LocalDate.of(2099, 3, 1), NAMES, new ListingOptions(null, null, null), status, 0)));
	}

}
