package lk.agritech.connect.marketplace.internal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.marketplace.internal.domain.ListingFilter;
import lk.agritech.connect.marketplace.internal.domain.ListingSort;
import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.marketplace.internal.repository.ListingPhotoQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries.FilterChoice;
import lk.agritech.connect.marketplace.internal.repository.ListingSearchQueries.FoundListing;
import lk.agritech.connect.marketplace.internal.web.dto.FoundListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingFilterOptionsResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSearchResponse;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.storage.FileLink;
import lk.agritech.connect.shared.storage.FileService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The produce search for buyers (ATC-057), with filters and sorting (ATC-058), and the
 * details of one listing (ATC-059).
 */
@Service
public class ListingSearchService {

	private final ListingSearchQueries listings;

	private final ListingPhotoQueries photos;

	private final FileService files;

	private final AccountsApi accounts;

	ListingSearchService(ListingSearchQueries listings, ListingPhotoQueries photos, FileService files,
			AccountsApi accounts) {
		this.listings = listings;
		this.photos = photos;
		this.files = files;
		this.accounts = accounts;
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
		List<FoundListingResponse> items = toResponses(
				this.listings.findPage(words, filter, sort, today, size, (long) page * size), 1);
		return new ListingSearchResponse(items, page, size, totalItems, (int) ((totalItems + size - 1) / size));
	}

	/** One listing that is for sale now. For any other listing the answer is 404. */
	@Transactional(readOnly = true)
	public FoundListingResponse details(long id) {
		FoundListing listing = this.listings.findForSale(id).orElseThrow(() -> new NotFoundException("Listing"));
		return toResponses(List.of(listing), Integer.MAX_VALUE).get(0);
	}

	/** One question for all listings of a page (ATC-060). */
	private Set<Long> verifiedSellers(List<FoundListing> found) {
		return this.accounts.findVerified(found.stream().map(FoundListing::farmerId).distinct().toList(), "FARMER");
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

	/**
	 * Call it only with listings that are for sale: that is the check before a link to a
	 * photo is made.
	 * @param mostPhotos of each listing
	 */
	private List<FoundListingResponse> toResponses(List<FoundListing> rows, int mostPhotos) {
		Map<Long, List<Long>> photoIds = this.photos.find(rows.stream().map(FoundListing::id).toList());
		photoIds.replaceAll((id, ids) -> ids.subList(0, Math.min(ids.size(), mostPhotos)));
		Map<Long, FileLink> links = this.files.links(photoIds.values().stream().flatMap(List::stream).toList());
		Set<Long> verified = verifiedSellers(rows);
		return rows.stream()
			.map((row) -> toResponse(row,
					photoIds.getOrDefault(row.id(), List.of())
						.stream()
						.map(links::get)
						.filter(Objects::nonNull)
						.map((link) -> link.url())
						.toList(),
					verified.contains(row.farmerId())))
			.toList();
	}

	private static FoundListingResponse toResponse(FoundListing row, List<String> photoUrls, boolean sellerVerified) {
		return new FoundListingResponse(row.id(), row.kind(), row.crop(), row.variety(), row.gradeCode(),
				row.quantityAvailable(), row.minOrderQuantity(), row.unit(), row.unitKind(), row.readyDate(),
				row.district(), row.askingPricePerUnit(), row.deliveryOption(), photoUrls, sellerVerified);
	}

}
