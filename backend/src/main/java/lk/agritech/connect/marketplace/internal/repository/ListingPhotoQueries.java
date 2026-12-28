package lk.agritech.connect.marketplace.internal.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The photos of produce listings (ATC-055), with plain SQL. */
@Repository
public class ListingPhotoQueries {

	private static final String FIND = """
			select listing_id, file_id from listing_photos
			where listing_id in (:listingIds)
			order by listing_id, sort_order
			""";

	private static final String USED_BY_ANOTHER = """
			select exists (select 1 from listing_photos where file_id in (:fileIds) and listing_id <> :listingId)
			""";

	private static final String REMOVE = "delete from listing_photos where listing_id = :listingId";

	private static final String ADD = """
			insert into listing_photos (listing_id, file_id, sort_order) values (:listingId, :fileId, :sortOrder)
			""";

	private final JdbcClient jdbc;

	ListingPhotoQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The file IDs of one listing, in the order to show them. */
	public List<Long> find(long listingId) {
		return find(List.of(listingId)).getOrDefault(listingId, List.of());
	}

	/**
	 * The file IDs of many listings in one query. A listing without photos is not in the
	 * map.
	 */
	public Map<Long, List<Long>> find(Collection<Long> listingIds) {
		Map<Long, List<Long>> photos = new HashMap<>();
		if (!listingIds.isEmpty()) {
			this.jdbc.sql(FIND).param("listingIds", listingIds).query((row) -> {
				photos.computeIfAbsent(row.getLong("listing_id"), (id) -> new ArrayList<>())
					.add(row.getLong("file_id"));
			});
		}
		return photos;
	}

	public boolean usedByAnotherListing(Collection<Long> fileIds, long listingId) {
		return this.jdbc.sql(USED_BY_ANOTHER)
			.param("fileIds", fileIds)
			.param("listingId", listingId)
			.query(Boolean.class)
			.single();
	}

	/** Puts these photos on the listing, in this order, in place of the earlier ones. */
	public void replace(long listingId, List<Long> fileIds) {
		this.jdbc.sql(REMOVE).param("listingId", listingId).update();
		for (int order = 0; order < fileIds.size(); order++) {
			this.jdbc.sql(ADD)
				.param("listingId", listingId)
				.param("fileId", fileIds.get(order))
				.param("sortOrder", order)
				.update();
		}
	}

}
