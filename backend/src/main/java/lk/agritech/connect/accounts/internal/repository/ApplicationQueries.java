package lk.agritech.connect.accounts.internal.repository;

import java.sql.Types;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for dealer and officer profiles, with plain SQL. */
@Repository
public class ApplicationQueries {

	private static final String SAVE_DEALER = """
			insert into dealer_profiles (user_id, business_name, registration_number, district_id, contact_phone)
			values (:userId, :businessName, :registrationNumber, :districtId, :phone)
			on conflict (user_id) do update
			set business_name = excluded.business_name, registration_number = excluded.registration_number,
			    district_id = excluded.district_id, contact_phone = excluded.contact_phone, updated_at = now()
			""";

	private static final String FIND_DEALER = """
			select business_name, registration_number, district_id, contact_phone from dealer_profiles
			where user_id = :userId
			""";

	private static final String SAVE_OFFICER = """
			insert into officer_profiles (user_id, officer_number, district_id, service_area, contact_phone)
			values (:userId, :officerNumber, :districtId, :serviceArea, :phone)
			on conflict (user_id) do update
			set officer_number = excluded.officer_number, district_id = excluded.district_id,
			    service_area = excluded.service_area, contact_phone = excluded.contact_phone, updated_at = now()
			""";

	private static final String FIND_OFFICER = """
			select officer_number, district_id, service_area, contact_phone from officer_profiles
			where user_id = :userId
			""";

	private final JdbcClient jdbc;

	ApplicationQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void saveDealer(long userId, DealerRow dealer) {
		this.jdbc.sql(SAVE_DEALER)
			.param("userId", userId)
			.param("businessName", dealer.businessName())
			.param("registrationNumber", dealer.registrationNumber())
			.param("districtId", dealer.districtId())
			.param("phone", dealer.phone(), Types.VARCHAR)
			.update();
	}

	public Optional<DealerRow> findDealer(long userId) {
		return this.jdbc.sql(FIND_DEALER)
			.param("userId", userId)
			.query((row, number) -> new DealerRow(row.getString("business_name"), row.getString("registration_number"),
					row.getInt("district_id"), row.getString("contact_phone")))
			.optional();
	}

	public void saveOfficer(long userId, OfficerRow officer) {
		this.jdbc.sql(SAVE_OFFICER)
			.param("userId", userId)
			.param("officerNumber", officer.officerNumber())
			.param("districtId", officer.districtId())
			.param("serviceArea", officer.serviceArea(), Types.VARCHAR)
			.param("phone", officer.phone(), Types.VARCHAR)
			.update();
	}

	public Optional<OfficerRow> findOfficer(long userId) {
		return this.jdbc.sql(FIND_OFFICER)
			.param("userId", userId)
			.query((row, number) -> new OfficerRow(row.getString("officer_number"), row.getInt("district_id"),
					row.getString("service_area"), row.getString("contact_phone")))
			.optional();
	}

	/** A dealer; {@code phone} is null when not given. */
	public record DealerRow(String businessName, String registrationNumber, int districtId, String phone) {

	}

	/** An officer; {@code serviceArea} and {@code phone} are null when not given. */
	public record OfficerRow(String officerNumber, int districtId, String serviceArea, String phone) {

	}

}
