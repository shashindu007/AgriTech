package lk.agritech.connect.guidance.internal.service;

import java.util.List;
import java.util.Map;

import lk.agritech.connect.guidance.internal.domain.GuidanceFilter;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.OfficerAdvice;
import lk.agritech.connect.guidance.internal.repository.GuidanceArticleRow;
import lk.agritech.connect.guidance.internal.repository.GuidanceDistrictQueries;
import lk.agritech.connect.guidance.internal.repository.GuidanceDistrictQueries.DistrictTag;
import lk.agritech.connect.guidance.internal.repository.GuidanceQueries;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceArticleSummary;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceCrop;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceDistrict;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFilterOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceSource;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceVersion;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Farmers browse published guidance by crop, crop stage and topic (ATC-039), and by the
 * district it is meant for (ATC-043). Only published articles are shown, each with its
 * tags, its source, its publish date and, when it was corrected after publishing, its
 * update date (ATC-040). High-risk articles tell the farmer to contact an officer
 * (ATC-044). An article in more than one language is one article, and says which
 * languages it has (ATC-046).
 */
@Service
public class GuidanceService {

	private final GuidanceQueries queries;

	private final GuidanceDistrictQueries districts;

	public GuidanceService(GuidanceQueries queries, GuidanceDistrictQueries districts) {
		this.queries = queries;
		this.districts = districts;
	}

	/** One page of published articles that match the filter, in the reader's language. */
	@Transactional(readOnly = true)
	public GuidanceListResponse list(GuidanceFilter filter, GuidanceLanguage language, int page, int size) {
		// The same filter for the count and the rows, so "page 1 of 3" is always right
		long totalItems = this.queries.count(filter);
		List<GuidanceArticleRow> rows = (totalItems == 0) ? List.of()
				: this.queries.findPage(filter, language, size, (long) page * size);
		// The districts of the whole page in one query
		Map<Long, List<DistrictTag>> tags = this.districts.findTags(rows.stream().map(GuidanceArticleRow::id).toList());
		List<GuidanceArticleSummary> items = rows.stream()
			.map((row) -> toSummary(row, tags.getOrDefault(row.id(), List.of())))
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
				toDistricts(this.districts.findTags(row.id())), row.language(), row.title(), row.body(), source(row),
				row.publishedAt(), row.updatedAt(), row.languages(), versions(row.id()), contactOfficer(row));
	}

	/** Crops and districts that have published guidance, for the filters. */
	@Transactional(readOnly = true)
	public GuidanceFilterOptionsResponse filterOptions() {
		return new GuidanceFilterOptionsResponse(this.queries.findFilterCrops()
			.stream()
			.map((crop) -> new GuidanceCrop(crop.id(), crop.nameEn(), crop.nameSi(), crop.nameTa()))
			.toList(), toDistricts(this.districts.findWithPublishedGuidance()));
	}

	static GuidanceArticleSummary toSummary(GuidanceArticleRow row, List<DistrictTag> districts) {
		return new GuidanceArticleSummary(row.id(), row.articleType(), crop(row), row.cropStage(), row.topic(),
				toDistricts(districts), row.language(), row.languages(), row.title(), source(row), row.publishedAt(),
				row.updatedAt(), contactOfficer(row));
	}

	static List<GuidanceDistrict> toDistricts(List<DistrictTag> tags) {
		return tags.stream()
			.map((tag) -> new GuidanceDistrict(tag.id(), tag.nameEn(), tag.nameSi(), tag.nameTa()))
			.toList();
	}

	private List<GuidanceVersion> versions(long id) {
		return this.queries.findPublishedVersions(id)
			.stream()
			.map((version) -> new GuidanceVersion(version.id(), version.language()))
			.toList();
	}

	private static boolean contactOfficer(GuidanceArticleRow row) {
		return OfficerAdvice.isNeeded(row.topic(), row.officerAdvised());
	}

	private static GuidanceCrop crop(GuidanceArticleRow row) {
		return (row.cropId() != null)
				? new GuidanceCrop(row.cropId(), row.cropNameEn(), row.cropNameSi(), row.cropNameTa()) : null;
	}

	private static GuidanceSource source(GuidanceArticleRow row) {
		return new GuidanceSource(row.sourceName(), row.sourceUrl(), row.sourcePublishedOn());
	}

}
