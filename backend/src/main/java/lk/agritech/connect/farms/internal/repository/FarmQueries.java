package lk.agritech.connect.farms.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for farms, with plain SQL. Every query is limited to one owner, so a farm
 * of another farmer is simply not found. Values from the user are always parameters,
 * never part of the SQL text (SQL injection).
 */
@Repository
public class FarmQueries {

	private static final String SELECT_FARMS = """
			select f.id, f.name, f.district_id, f.village,
			       (select count(*) from plots p where p.farm_id = f.id and p.archived_at is null) as plot_count
			from farms f
			where f.farmer_id = :ownerId
			""";

	private static final String LIST = SELECT_FARMS + " order by lower(f.name)";

	private static final String FIND = SELECT_FARMS + " and f.id = :id";

	/**
	 * A second farm with the same name is skipped by the unique index (409 in the
	 * caller).
	 */
	private static final String INSERT = """
			insert into farms (farmer_id, name, district_id, village)
			values (:ownerId, :name, :districtId, :village)
			on conflict (farmer_id, (lower(name))) do nothing
			returning id
			""";

	private static final String UPDATE = """
			update farms set name = :name, district_id = :districtId, village = :village, updated_at = now()
			where id = :id and farmer_id = :ownerId
			""";

	private static final String DISTRICT_EXISTS = """
			select exists (select 1 from districts where id = :id and is_active)
			""";

	private final JdbcClient jdbc;

	FarmQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public List<FarmRow> list(long ownerId) {
		return this.jdbc.sql(LIST).param("ownerId", ownerId).query(FarmQueries::row).list();
	}

	public Optional<FarmRow> find(long farmId, long ownerId) {
		return this.jdbc.sql(FIND).param("ownerId", ownerId).param("id", farmId).query(FarmQueries::row).optional();
	}

	/**
	 * @return the new ID, or empty when this owner already has a farm with this name
	 */
	public Optional<Long> insert(long ownerId, String name, short districtId, String village) {
		Map<String, Object> params = values(name, districtId, village);
		params.put("ownerId", ownerId);
		return this.jdbc.sql(INSERT).params(params).query(Long.class).optional();
	}

	/**
	 * @return whether the farm was changed (false when it is not this owner's)
	 * @throws org.springframework.dao.DuplicateKeyException when the new name is used by
	 * another farm of this owner
	 */
	public boolean update(long farmId, long ownerId, String name, short districtId, String village) {
		Map<String, Object> params = values(name, districtId, village);
		params.put("id", farmId);
		params.put("ownerId", ownerId);
		return this.jdbc.sql(UPDATE).params(params).update() == 1;
	}

	public boolean districtExists(short districtId) {
		return Boolean.TRUE
			.equals(this.jdbc.sql(DISTRICT_EXISTS).param("id", districtId).query(Boolean.class).single());
	}

	/** HashMap, because Map.of does not allow null values (the village can be empty). */
	private static Map<String, Object> values(String name, short districtId, String village) {
		Map<String, Object> params = new HashMap<>();
		params.put("name", name);
		params.put("districtId", districtId);
		params.put("village", village);
		return params;
	}

	private static FarmRow row(ResultSet row, int number) throws SQLException {
		return new FarmRow(row.getLong("id"), row.getString("name"), row.getShort("district_id"),
				row.getString("village"), row.getInt("plot_count"));
	}

	/** One farm with the number of its plots in use. */
	public record FarmRow(long id, String name, short districtId, String village, int plotCount) {

	}

}
