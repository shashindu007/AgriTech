package lk.agritech.connect.marketplace.internal.service;

import java.util.List;

import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries.FoundListing;
import lk.agritech.connect.marketplace.internal.web.dto.FoundListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSearchResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The produce search for buyers (ATC-057). */
@Service
public class ListingSearchService {

	private final ListingSearchQueries listings;

	ListingSearchService(ListingSearchQueries listings) {
		this.listings = listings;
	}

	/**
	 * One page of the active listings that match the text; without text, all of them.
	 * @param text words from a crop or variety name, or null
	 */
	@Transactional(readOnly = true)
	public ListingSearchResponse search(String text, int page, int size) {
		SearchWords words = SearchWords.of(text);
		long totalItems = this.listings.count(words);
		List<FoundListingResponse> items = this.listings.findPage(words, size, (long) page * size)
			.stream()
			.map(ListingSearchService::toResponse)
			.toList();
		return new ListingSearchResponse(items, page, size, totalItems, (int) ((totalItems + size - 1) / size));
	}

	private static FoundListingResponse toResponse(FoundListing row) {
		return new FoundListingResponse(row.id(), row.kind(), row.crop(), row.variety(), row.gradeCode(),
				row.quantityAvailable(), row.unit(), row.readyDate(), row.district());
	}

}
