package lk.agritech.connect.crops.internal.repository;

import java.sql.Types;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the photos of crop records (ATC-023), with plain SQL. These queries
 * do not check the owner, so the service checks the crop cycle first.
 */
@Repository
public class RecordPhotoQueries {

	private static final String LIST = """
			select id, file_id, caption, activity_id, harvest_id from record_photos
			where crop_cycle_id = :cycleId
			order by id
			""";

	/**
	 * The lock makes other photo changes of the cycle wait, and also a stage change to
	 * "completed".
	 */
	private static final String LOCK_ACTIVE = """
			select id from crop_cycles where id = :cycleId and status = 'ACTIVE' for no key update
			""";

	private static final String HAS_ACTIVITY = """
			select exists (select 1 from farm_activities where id = :id and crop_cycle_id = :cycleId)
			""";

	private static final String HAS_HARVEST = """
			select exists (select 1 from harvests where id = :id and crop_cycle_id = :cycleId)
			""";

	private static final String INSERT = """
			insert into record_photos (crop_cycle_id, activity_id, harvest_id, file_id, caption)
			values (:cycleId, :activityId, :harvestId, :fileId, :caption)
			on conflict (file_id) do nothing
			returning id
			""";

	private static final String DELETE = "delete from record_photos where id = :id and crop_cycle_id = :cycleId";

	private final JdbcClient jdbc;

	RecordPhotoQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** All photos of a cycle and its records, the oldest first. */
	public List<PhotoRow> list(long cycleId) {
		return this.jdbc.sql(LIST)
			.param("cycleId", cycleId)
			// getObject keeps an empty ID as null (getLong would turn it into 0)
			.query((row, number) -> new PhotoRow(row.getLong("id"),
					new Photo(row.getLong("file_id"), row.getString("caption"),
							row.getObject("activity_id", Long.class), row.getObject("harvest_id", Long.class))))
			.list();
	}

	/**
	 * Call it before a change, in the same transaction.
	 * @return false when the cycle is not active any more
	 */
	public boolean lockActiveCycle(long cycleId) {
		return this.jdbc.sql(LOCK_ACTIVE).param("cycleId", cycleId).query(Long.class).optional().isPresent();
	}

	public boolean hasActivity(long cycleId, long activityId) {
		return exists(HAS_ACTIVITY, cycleId, activityId);
	}

	public boolean hasHarvest(long cycleId, long harvestId) {
		return exists(HAS_HARVEST, cycleId, harvestId);
	}

	/**
	 * @return the ID of the new row, or empty when a record already has this photo
	 */
	public Optional<Long> insert(long cycleId, Photo photo) {
		return this.jdbc.sql(INSERT)
			.param("cycleId", cycleId)
			.param("activityId", photo.activityId(), Types.BIGINT)
			.param("harvestId", photo.harvestId(), Types.BIGINT)
			.param("fileId", photo.fileId())
			.param("caption", photo.caption(), Types.VARCHAR)
			.query(Long.class)
			.optional();
	}

	/**
	 * @return false when the cycle has no such photo
	 */
	public boolean delete(long cycleId, long photoId) {
		return this.jdbc.sql(DELETE).param("cycleId", cycleId).param("id", photoId).update() == 1;
	}

	private boolean exists(String sql, long cycleId, long id) {
		return this.jdbc.sql(sql).param("cycleId", cycleId).param("id", id).query(Boolean.class).single();
	}

	/**
	 * What the farmer entered. Without an activity and a harvest it is a photo of the
	 * crop itself.
	 */
	public record Photo(long fileId, String caption, Long activityId, Long harvestId) {

		public boolean isOfSameRecord(Photo other) {
			return Objects.equals(this.activityId, other.activityId) && Objects.equals(this.harvestId, other.harvestId);
		}

	}

	/** A saved photo. */
	public record PhotoRow(long id, Photo photo) {

	}

}
