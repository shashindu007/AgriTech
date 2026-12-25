package lk.agritech.connect.accounts.internal.repository;

import java.sql.Types;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for buyer profiles, with plain SQL. */
@Repository
public class BuyerQueries {

	private static final String INSERT = """
			insert into buyer_profiles (user_id, business_name, district_id, contact_phone)
			values (:userId, :businessName, :districtId, :phone)
			""";

	private static final String UPDATE = """
			update buyer_profiles
			set business_name = :businessName, district_id = :districtId, contact_phone = :phone, updated_at = now()
			where user_id = :userId
			""";

	private static final String FIND = """
			select u.full_name, b.business_name, b.district_id, b.contact_phone
			from buyer_profiles b join users u on u.id = b.user_id
			where b.user_id = :userId
			""";

	private final JdbcClient jdbc;

	BuyerQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void insert(long userId, String businessName, int districtId, String phone) {
		save(INSERT, userId, businessName, districtId, phone);
	}

	public void update(long userId, String businessName, int districtId, String phone) {
		save(UPDATE, userId, businessName, districtId, phone);
	}

	private void save(String sql, long userId, String businessName, int districtId, String phone) {
		this.jdbc.sql(sql)
			.param("userId", userId)
			.param("businessName", businessName, Types.VARCHAR)
			.param("districtId", districtId)
			.param("phone", phone, Types.VARCHAR)
			.update();
	}

	public Optional<BuyerRow> find(long userId) {
		return this.jdbc.sql(FIND)
			.param("userId", userId)
			.query((row, number) -> new BuyerRow(row.getString("full_name"), row.getString("business_name"),
					row.getInt("district_id"), row.getString("contact_phone")))
			.optional();
	}

	/** A buyer; business name and phone are null when not given. */
	public record BuyerRow(String fullName, String businessName, int districtId, String phone) {

	}

}
