package lk.agritech.connect.marketplace.internal.service;

import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.marketplace.internal.domain.ListingFilter;
import lk.agritech.connect.marketplace.internal.domain.ListingSort;
import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries.FilterChoice;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries.FoundListing;
import lk.agritech.connect.marketplace.internal.web.dto.FoundListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingFilterOptionsResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSearchResponse;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The produce search for buyers (ATC-057), with filters and sorting (ATC-058), and the
 * details of one listing (ATC-059).
 */
@Service
public class ListingSearchService {

	private final ListingSearchQueries listings;

	ListingSearchService(ListingSearchQueries listings) {
		this.listings = listings;
	}

	/**
	 * One page of the active listings that match the text and the filter. Without text,
	 * every crop and variety matches.
	 * @param text words from a crop or variety name, or null
	 */
	@Transactional(readOnly = true)
	public ListingSearchResponse search(String text, ListingFilter filter, ListingSort sort, int page, int size) {
		SearchWords words = SearchWords.of(text);
		long totalItems = this.listings.count(words, filter);
		LocalDate today = LocalDate.now(ListingService.SRI_LANKA);
		List<FoundListingResponse> items = this.listings.findPage(words, filter, sort, today, size, (long) page * size)
			.stream()
			.map(ListingSearchService::toResponse)
			.toList();
		return new ListingSearchResponse(items, page, size, totalItems, (int) ((totalItems + size - 1) / size));
	}

	/** One listing that is for sale now. For any other listing the answer is 404. */
	@Transactional(readOnly = true)
	public FoundListingResponse details(long id) {
		return this.listings.findForSale(id)
			.map(ListingSearchService::toResponse)
			.orElseThrow(() -> new NotFoundException("Listing"));
	}

	/** What the filters can offer: only what is for sale now. */
	@Transactional(readOnly = true)
	public ListingFilterOptionsResponse filterOptions() {
		return new ListingFilterOptionsResponse(choices(this.listings.crops()), choices(this.listings.districts()),
				this.listings.grades());
	}

	private static List<ListingFilterOptionsResponse.FilterChoice> choices(List<FilterChoice> rows) {
		return rows.stream()
			.map((row) -> new ListingFilterOptionsResponse.FilterChoice(row.id(), row.nameEn(), row.nameSi(),
					row.nameTa()))
			.toList();
	}

	private static FoundListingResponse toResponse(FoundListing row) {
		return new FoundListingResponse(row.id(), row.kind(), row.crop(), row.variety(), row.gradeCode(),
				row.quantityAvailable(), row.minOrderQuantity(), row.unit(), row.unitKind(), row.readyDate(),
				row.district(), row.askingPricePerUnit(), row.deliveryOption());
	}

}
