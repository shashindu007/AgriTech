package lk.agritech.connect.marketplace.internal.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for the orders that come from accepted offers (ATC-066). */
@Repository
public class OrderQueries {

	/** The terms come from the saved offer, so they are what the buyer offered. */
	private static final String INSERT = """
			insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
			                    total_amount_lkr, collection_terms)
			select o.id, l.id, l.farmer_id, o.buyer_id, o.quantity, l.unit_id, o.price_per_unit, o.total_value, o.notes
			from offers o
			    join produce_listings l on l.id = o.listing_id
			where o.id = :offerId
			returning id
			""";

	private static final String INSERT_FIRST_STATUS = """
			insert into order_status_history (order_id, to_status, changed_by)
			select id, status, farmer_id from orders where id = :id
			""";

	private final JdbcClient jdbc;

	OrderQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Makes the order of an accepted offer, with the first row of its history.
	 * @return the ID of the new order
	 */
	public long insert(long offerId) {
		long orderId = this.jdbc.sql(INSERT).param("offerId", offerId).query(Long.class).single();
		this.jdbc.sql(INSERT_FIRST_STATUS).param("id", orderId).update();
		return orderId;
	}

}
