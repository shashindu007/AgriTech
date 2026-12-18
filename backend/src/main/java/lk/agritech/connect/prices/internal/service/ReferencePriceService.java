package lk.agritech.connect.prices.internal.service;

import java.util.List;

import lk.agritech.connect.prices.internal.domain.PriceFilter;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.MarketPriceQueries.PriceListSummary;
import lk.agritech.connect.prices.internal.repository.MarketPriceRow;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceFilterOptionsResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceListResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The reference price list (ATC-047) and its filters (ATC-048): reads one page of the
 * prices the user asked for and turns each row into the response the screen needs.
 */
@Service
@Transactional(readOnly = true)
public class ReferencePriceService {

	static final String DATES_BACKWARDS = "The 'from' date must be on or before the 'to' date.";

	private final MarketPriceQueries queries;

	public ReferencePriceService(MarketPriceQueries queries) {
		this.queries = queries;
	}

	/**
	 * One page of the reference prices that match the filter, newest report first.
	 * @param filter what to show; {@link PriceFilter#NONE} for every price
	 * @param page page number, starting at 0
	 * @param size rows per page, at least 1
	 * @throws ApiException {@code BAD_REQUEST} when the date range ends before it starts
	 */
	public PriceListResponse list(PriceFilter filter, int page, int size) {
		if (filter.datesBackwards()) {
			throw new ApiException(ErrorCode.BAD_REQUEST, DATES_BACKWARDS);
		}
		// The same filter for the count and the rows, so "page 1 of 3" is always right
		PriceListSummary summary = this.queries.summary(filter);
		long totalItems = summary.totalItems();
		List<MarketPriceResponse> items = (totalItems == 0) ? List.of()
				: this.queries.findPage(filter, size, (long) page * size)
					.stream()
					.map(ReferencePriceService::toResponse)
					.toList();
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new PriceListResponse(items, page, size, totalItems, totalPages, summary.lastUpdatedAt());
	}

	/**
	 * The crops and markets that have prices, for the filter lists on the price screen.
	 */
	public PriceFilterOptionsResponse filterOptions() {
		List<MarketPriceResponse.Crop> crops = this.queries.findFilterCrops()
			.stream()
			.map((crop) -> new MarketPriceResponse.Crop(crop.id(), crop.nameEn(), crop.nameSi(), crop.nameTa()))
			.toList();
		List<MarketPriceResponse.Market> markets = this.queries.findFilterMarkets()
			.stream()
			.map((market) -> new MarketPriceResponse.Market(market.id(), market.name(), market.districtId()))
			.toList();
		return new PriceFilterOptionsResponse(crops, markets);
	}

	static MarketPriceResponse toResponse(MarketPriceRow row) {
		return new MarketPriceResponse(row.id(),
				new MarketPriceResponse.Crop(row.cropId(), row.cropNameEn(), row.cropNameSi(), row.cropNameTa()),
				row.varietyName(), new MarketPriceResponse.Market(row.marketId(), row.marketName(), row.districtId()),
				row.priceType(),
				new MarketPriceResponse.Unit(row.unitCode(), row.unitNameEn(), row.unitNameSi(), row.unitNameTa()),
				row.priceMinLkr(), row.priceMaxLkr(), row.priceAvgLkr(), row.reportDate(),
				new MarketPriceResponse.Source(row.sourceCode(), row.sourceName(), row.sourceUpdateFrequency()),
				row.updatedAt());
	}

}
