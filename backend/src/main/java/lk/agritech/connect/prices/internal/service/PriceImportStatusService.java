package lk.agritech.connect.prices.internal.service;

import java.util.List;

import lk.agritech.connect.prices.internal.repository.PriceImportStatusQueries;
import lk.agritech.connect.prices.internal.web.dto.LatestPriceImportResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceImportProblemListResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceImportProblemResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * How fresh the prices are and which imports had problems, for administrators (ATC-094).
 * A file that could not be read at all is not an import, so it is not in the list.
 */
@Service
public class PriceImportStatusService {

	private final PriceImportStatusQueries queries;

	PriceImportStatusService(PriceImportStatusQueries queries) {
		this.queries = queries;
	}

	/** The newest report of every price source. */
	@Transactional(readOnly = true)
	public List<LatestPriceImportResponse> latest() {
		return this.queries.findLatest();
	}

	/** One page of the imports that did not save every row. */
	@Transactional(readOnly = true)
	public PriceImportProblemListResponse problems(int page, int size) {
		long totalItems = this.queries.countProblems();
		List<PriceImportProblemResponse> items = this.queries.findProblems(size, (long) page * size);
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new PriceImportProblemListResponse(items, page, size, totalItems, totalPages);
	}

}
