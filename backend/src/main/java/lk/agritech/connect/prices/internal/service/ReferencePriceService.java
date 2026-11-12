package lk.agritech.connect.prices.internal.service;

import java.util.List;

import lk.agritech.connect.prices.internal.repository.MarketPriceQueries;
import lk.agritech.connect.prices.internal.repository.MarketPriceRow;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceListResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The reference price list (ATC-047): reads one page of prices and turns each row into
 * the response the screen needs.
 */
@Service
@Transactional(readOnly = true)
public class ReferencePriceService {

	private final MarketPriceQueries queries;

	public ReferencePriceService(MarketPriceQueries queries) {
		this.queries = queries;
	}

	/**
	 * One page of reference prices, newest report first.
	 * @param page page number, starting at 0
	 * @param size rows per page, at least 1
	 */
	public PriceListResponse list(int page, int size) {
		long totalItems = this.queries.count();
		List<MarketPriceResponse> items = (totalItems == 0) ? List.of()
				: this.queries.findPage(size, (long) page * size)
					.stream()
					.map(ReferencePriceService::toResponse)
					.toList();
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new PriceListResponse(items, page, size, totalItems, totalPages);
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
