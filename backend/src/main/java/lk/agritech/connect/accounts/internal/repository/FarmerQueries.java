package lk.agritech.connect.accounts.internal.repository;

import java.sql.Types;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for farmer profiles (ATC-004), with plain SQL. */
@Repository
public class FarmerQueries {

	private static final String INSERT = """
			insert into farmer_profiles (user_id, district_id, village, contact_phone, farming_since, about)
			values (:userId, :districtId, :village, :phone, :farmingSince, :about)
			""";

	private static final String UPDATE = """
			update farmer_profiles
			set district_id = :districtId, village = :village, contact_phone = :phone,
			    farming_since = :farmingSince, about = :about, updated_at = now()
			where user_id = :userId
			""";

	private static final String FIND = """
			select u.full_name, f.district_id, f.village, f.contact_phone, f.farming_since, f.about
			from farmer_profiles f join users u on u.id = f.user_id
			where f.user_id = :userId
			""";

	private final JdbcClient jdbc;

	FarmerQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void insert(long userId, FarmerValues values) {
		save(INSERT, userId, values);
	}

	public void update(long userId, FarmerValues values) {
		save(UPDATE, userId, values);
	}

	public Optional<FarmerRow> find(long userId) {
		return this.jdbc.sql(FIND).param("userId", userId).query((row, number) -> {
			int farmingSince = row.getInt("farming_since");
			return new FarmerRow(row.getString("full_name"),
					new FarmerValues(row.getInt("district_id"), row.getString("village"),
							row.getString("contact_phone"), row.wasNull() ? null : farmingSince,
							row.getString("about")));
		}).optional();
	}

	private void save(String sql, long userId, FarmerValues values) {
		this.jdbc.sql(sql)
			.param("userId", userId)
			.param("districtId", values.districtId())
			.param("village", values.village(), Types.VARCHAR)
			.param("phone", values.phone(), Types.VARCHAR)
			.param("farmingSince", values.farmingSince(), Types.SMALLINT)
			.param("about", values.about(), Types.VARCHAR)
			.update();
	}

	/**
	 * What a farmer tells about themselves; everything but the district can be null.
	 *
	 * @param phone {@code +94} and 9 digits
	 * @param farmingSince the year the farmer started farming
	 */
	public record FarmerValues(int districtId, String village, String phone, Integer farmingSince, String about) {

	}

	/** A farmer with the name of the account. */
	public record FarmerRow(String fullName, FarmerValues values) {

	}

}
