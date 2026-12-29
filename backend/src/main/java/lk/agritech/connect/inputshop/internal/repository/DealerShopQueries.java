package lk.agritech.connect.inputshop.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for the shops of dealers (ATC-077), with plain SQL. */
@Repository
public class DealerShopQueries {

	private static final String FIND = """
			select description, address, contact_phone, opening_hours,
			       st_y(location::geometry) as latitude, st_x(location::geometry) as longitude
			from dealer_shops where dealer_id = :dealerId
			""";

	/**
	 * One shop for each dealer. The place is NULL without coordinates: these functions
	 * give NULL for a NULL number.
	 */
	private static final String SAVE = """
			insert into dealer_shops (dealer_id, description, address, contact_phone, opening_hours, location)
			values (:dealerId, :description, :address, :phone, :openingHours,
			        st_setsrid(st_makepoint(cast(:longitude as double precision), cast(:latitude as double precision)),
			                   4326)::geography)
			on conflict (dealer_id) do update
			set description = excluded.description, address = excluded.address,
			    contact_phone = excluded.contact_phone, opening_hours = excluded.opening_hours,
			    location = excluded.location, updated_at = now()
			""";

	private final JdbcClient jdbc;

	DealerShopQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<ShopRow> find(long dealerId) {
		return this.jdbc.sql(FIND)
			.param("dealerId", dealerId)
			.query((row, number) -> new ShopRow(row.getString("description"), row.getString("address"),
					row.getString("contact_phone"), row.getString("opening_hours"), point(row)))
			.optional();
	}

	public void save(long dealerId, ShopRow shop) {
		Point point = shop.point();
		this.jdbc.sql(SAVE)
			.param("dealerId", dealerId)
			.param("description", shop.description(), Types.VARCHAR)
			.param("address", shop.address())
			.param("phone", shop.phone())
			.param("openingHours", shop.openingHours(), Types.VARCHAR)
			.param("latitude", (point != null) ? point.latitude() : null, Types.NUMERIC)
			.param("longitude", (point != null) ? point.longitude() : null, Types.NUMERIC)
			.update();
	}

	private static Point point(ResultSet row) throws SQLException {
		BigDecimal latitude = row.getBigDecimal("latitude");
		return (latitude != null) ? new Point(latitude, row.getBigDecimal("longitude")) : null;
	}

	/**
	 * What a dealer wrote about the shop. The description, opening hours and point are
	 * null when not given.
	 */
	public record ShopRow(String description, String address, String phone, String openingHours, Point point) {

	}

	/** Where the shop is, in degrees. */
	public record Point(BigDecimal latitude, BigDecimal longitude) {

	}

}
