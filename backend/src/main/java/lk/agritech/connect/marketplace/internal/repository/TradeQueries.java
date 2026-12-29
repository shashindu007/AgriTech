package lk.agritech.connect.marketplace.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import lk.agritech.connect.marketplace.Trade;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Finds an offer together with its order (ATC-075), with plain SQL. */
@Repository
public class TradeQueries {

	private static final String SELECT = """
			select o.id as offer_id, o.status as offer_status, r.id as order_id, r.status as order_status,
			       l.id as listing_id, l.farmer_id, o.buyer_id,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta
			from offers o
			    join produce_listings l on l.id = o.listing_id
			    join crops c on c.id = l.crop_id
			    join units u on u.id = l.unit_id
			    left join orders r on r.offer_id = o.id
			""";

	private static final String BY_OFFER = SELECT + "where o.id = :id";

	private static final String BY_ORDER = SELECT + "where r.id = :id";

	private final JdbcClient jdbc;

	TradeQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<Trade> findByOffer(long offerId) {
		return this.jdbc.sql(BY_OFFER).param("id", offerId).query(TradeQueries::trade).optional();
	}

	public Optional<Trade> findByOrder(long orderId) {
		return this.jdbc.sql(BY_ORDER).param("id", orderId).query(TradeQueries::trade).optional();
	}

	private static Trade trade(ResultSet row, int number) throws SQLException {
		return new Trade(row.getLong("offer_id"), row.getString("offer_status"), row.getObject("order_id", Long.class),
				row.getString("order_status"), row.getLong("listing_id"), row.getLong("farmer_id"),
				row.getLong("buyer_id"), ListingQueries.names(row, "crop"), ListingQueries.names(row, "unit"));
	}

}
