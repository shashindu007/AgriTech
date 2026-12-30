package lk.agritech.connect.inputshop.internal.repository;

import java.math.BigDecimal;
import java.sql.Types;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.inputshop.internal.repository.InputOrderQueries.OrderRow;
import lk.agritech.connect.inputshop.internal.web.dto.PlaceOrderRequest;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the orders and enquiries of a farmer (ATC-082), with plain SQL. Every
 * question about an order is about one farmer, so nobody can read the orders of another
 * one.
 */
@Repository
public class PlacedOrderQueries {

	/** The dealer cannot change the price or the stock until the order is saved. */
	private static final String LOCK_PRODUCT = """
			select price_lkr, stock_qty from input_products where id = :id and status = 'ACTIVE' for share
			""";

	private static final String INSERT = """
			insert into input_orders (buyer_id, dealer_id, kind, total_lkr, message, collection_preference)
			values (:farmerId, :dealerId, :kind, :total, :message, :collection)
			returning id
			""";

	private static final String INSERT_ITEM = """
			insert into input_order_items (order_id, product_id, quantity, unit_price_lkr)
			values (:orderId, :productId, :quantity, :unitPrice)
			""";

	private static final String SELECT = """
			select o.id, o.dealer_id, o.buyer_id, o.kind, o.status, o.total_lkr, o.message, o.created_at,
			       o.collection_preference,
			       exists (select 1 from dealer_shops d where d.dealer_id = o.dealer_id) as has_shop
			from input_orders o where o.buyer_id = :farmerId
			""";

	private static final String PAGE = SELECT + """
			order by o.created_at desc, o.id desc limit :size offset :offset
			""";

	private static final String FIND = SELECT + " and o.id = :id";

	private final JdbcClient jdbc;

	PlacedOrderQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The price and stock that count for an order; empty when it is not approved now. */
	public Optional<Offer> lockProduct(long productId) {
		return this.jdbc.sql(LOCK_PRODUCT)
			.param("id", productId)
			.query((row, number) -> new Offer(row.getBigDecimal("price_lkr"), row.getInt("stock_qty")))
			.optional();
	}

	/**
	 * Saves an order or enquiry about one product.
	 * @param total null for an enquiry
	 */
	public long insert(long farmerId, long dealerId, PlaceOrderRequest request, BigDecimal unitPrice,
			BigDecimal total) {
		long orderId = this.jdbc.sql(INSERT)
			.param("farmerId", farmerId)
			.param("dealerId", dealerId)
			.param("kind", request.kind().name())
			.param("total", total, Types.NUMERIC)
			.param("message", request.message(), Types.VARCHAR)
			.param("collection", (request.collection() != null) ? request.collection().name() : null, Types.VARCHAR)
			.query(Long.class)
			.single();
		this.jdbc.sql(INSERT_ITEM)
			.param("orderId", orderId)
			.param("productId", request.productId())
			// An enquiry says only which product it is about
			.param("quantity", (request.quantity() != null) ? request.quantity() : 1)
			.param("unitPrice", unitPrice)
			.update();
		return orderId;
	}

	/** The newest first. */
	public List<PlacedRow> findPage(long farmerId, int size, long offset) {
		return this.jdbc.sql(PAGE)
			.param("farmerId", farmerId)
			.param("size", size)
			.param("offset", offset)
			.query((row, number) -> new PlacedRow(InputOrderQueries.row(row, number), row.getBoolean("has_shop")))
			.list();
	}

	public long count(long farmerId) {
		return this.jdbc.sql("select count(*) from input_orders where buyer_id = :farmerId")
			.param("farmerId", farmerId)
			.query(Long.class)
			.single();
	}

	/** The order, when it is this farmer's. */
	public Optional<PlacedRow> find(long orderId, long farmerId) {
		return this.jdbc.sql(FIND)
			.param("farmerId", farmerId)
			.param("id", orderId)
			.query((row, number) -> new PlacedRow(InputOrderQueries.row(row, number), row.getBoolean("has_shop")))
			.optional();
	}

	/** The price of one package and the packages in stock. */
	public record Offer(BigDecimal price, int stock) {

	}

	/**
	 * An order of the farmer.
	 *
	 * @param hasShop whether the dealer saved a shop (ATC-077)
	 */
	public record PlacedRow(OrderRow row, boolean hasShop) {

	}

}
