package lk.agritech.connect.shared.storage;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for uploaded files, with plain SQL. */
@Repository
class FileQueries {

	private static final String UPLOADED_TODAY = """
			select count(*) from files where owner_id = :ownerId and created_at > now() - interval '1 day'
			""";

	private static final String INSERT = """
			insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
			values (:ownerId, :purpose, :contentType, :size, :key, 'CLEAN')
			returning id
			""";

	private static final String FIND = """
			select owner_id, storage_key from files where id = :id and scan_status = 'CLEAN'
			""";

	private static final String FIND_KEYS = """
			select id, storage_key from files where id in (:ids) and scan_status = 'CLEAN'
			""";

	private static final String COUNT_OWNED = """
			select count(*) from files
			where id in (:ids) and owner_id = :ownerId and purpose = :purpose and scan_status = 'CLEAN'
			""";

	private static final String DELETE = """
			delete from files where id = :id and owner_id = :ownerId returning storage_key
			""";

	private final JdbcClient jdbc;

	FileQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	int uploadedToday(long ownerId) {
		return this.jdbc.sql(UPLOADED_TODAY).param("ownerId", ownerId).query(Integer.class).single();
	}

	long insert(long ownerId, FilePurpose purpose, String contentType, int size, String key) {
		return this.jdbc.sql(INSERT)
			.param("ownerId", ownerId)
			.param("purpose", purpose.name())
			.param("contentType", contentType)
			.param("size", size)
			.param("key", key)
			.query(Long.class)
			.single();
	}

	Optional<FileRow> find(long id) {
		return this.jdbc.sql(FIND)
			.param("id", id)
			.query((row, number) -> new FileRow(row.getLong("owner_id"), row.getString("storage_key")))
			.optional();
	}

	/** Storage keys by file ID, only of files that are there and checked. */
	Map<Long, String> findKeys(Collection<Long> ids) {
		Map<Long, String> keys = new HashMap<>();
		this.jdbc.sql(FIND_KEYS).param("ids", ids).query((row) -> {
			keys.put(row.getLong("id"), row.getString("storage_key"));
		});
		return keys;
	}

	int countOwned(Collection<Long> ids, long ownerId, FilePurpose purpose) {
		return this.jdbc.sql(COUNT_OWNED)
			.param("ids", ids)
			.param("ownerId", ownerId)
			.param("purpose", purpose.name())
			.query(Integer.class)
			.single();
	}

	/**
	 * @return the storage key of the removed file, or empty when it is not the owner's
	 */
	Optional<String> delete(long id, long ownerId) {
		return this.jdbc.sql(DELETE).param("id", id).param("ownerId", ownerId).query(String.class).optional();
	}

	record FileRow(long ownerId, String storageKey) {

	}

}
