package lk.agritech.connect.guidance.internal.service;

import java.util.List;

import lk.agritech.connect.guidance.internal.domain.GuidanceFilter;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.repository.GuidanceArticleRow;
import lk.agritech.connect.guidance.internal.repository.GuidanceQueries;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceArticleSummary;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceCrop;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFilterOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceSource;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Farmers browse published guidance by crop, crop stage and topic (ATC-039). Only
 * published articles are shown, each with its source, its publish date and, when it was
 * corrected after publishing, its update date (ATC-040).
 */
@Service
public class GuidanceService {

	private final GuidanceQueries queries;

	public GuidanceService(GuidanceQueries queries) {
		this.queries = queries;
	}

	/** One page of published articles that match the filter, in the reader's language. */
	@Transactional(readOnly = true)
	public GuidanceListResponse list(GuidanceFilter filter, GuidanceLanguage language, int page, int size) {
		// The same filter for the count and the rows, so "page 1 of 3" is always right
		long totalItems = this.queries.count(filter);
		List<GuidanceArticleSummary> items = (totalItems == 0) ? List.of()
				: this.queries.findPage(filter, language, size, (long) page * size)
					.stream()
					.map(GuidanceService::toSummary)
					.toList();
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new GuidanceListResponse(items, page, size, totalItems, totalPages);
	}

	/**
	 * One published article with its text.
	 * @throws NotFoundException when there is no published article with this ID (a draft
	 * is "not found" too, so drafts stay hidden)
	 */
	@Transactional(readOnly = true)
	public GuidanceArticleResponse get(long id) {
		GuidanceArticleRow row = this.queries.findPublished(id)
			.orElseThrow(() -> new NotFoundException("Guidance article"));
		return new GuidanceArticleResponse(row.id(), row.articleType(), crop(row), row.cropStage(), row.topic(),
				row.language(), row.title(), row.body(), source(row), row.publishedAt(), row.updatedAt(),
				row.languages());
	}

	/** Crops that have published guidance, for the crop filter. */
	@Transactional(readOnly = true)
	public GuidanceFilterOptionsResponse filterOptions() {
		return new GuidanceFilterOptionsResponse(this.queries.findFilterCrops()
			.stream()
			.map((crop) -> new GuidanceCrop(crop.id(), crop.nameEn(), crop.nameSi(), crop.nameTa()))
			.toList());
	}

	static GuidanceArticleSummary toSummary(GuidanceArticleRow row) {
		return new GuidanceArticleSummary(row.id(), row.articleType(), crop(row), row.cropStage(), row.topic(),
				row.language(), row.title(), source(row), row.publishedAt(), row.updatedAt());
	}

	private static GuidanceCrop crop(GuidanceArticleRow row) {
		return (row.cropId() != null)
				? new GuidanceCrop(row.cropId(), row.cropNameEn(), row.cropNameSi(), row.cropNameTa()) : null;
	}

	private static GuidanceSource source(GuidanceArticleRow row) {
		return new GuidanceSource(row.sourceName(), row.sourceUrl(), row.sourcePublishedOn());
	}

}
