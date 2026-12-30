package lk.agritech.connect.inputshop.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.inputshop.internal.domain.CollectionPreference;
import lk.agritech.connect.inputshop.internal.domain.InputOrder;
import lk.agritech.connect.inputshop.internal.domain.InputOrderKind;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for orders and enquiries to dealers (ATC-083), with plain SQL. Every
 * question is about one dealer, so nobody can read the orders of another one.
 */
@Repository
public class InputOrderQueries {

	private static final String SELECT = """
			select o.id, o.dealer_id, o.buyer_id, o.kind, o.status, o.total_lkr, o.message, o.created_at,
			       o.collection_preference
			from input_orders o where o.dealer_id = :dealerId
			""";

	private static final String PAGE = SELECT + """
			  and (cast(:status as varchar) is null or o.status = :status)
			order by o.created_at desc, o.id desc
			limit :size offset :offset
			""";

	private static final String FIND = SELECT + " and o.id = :id";

	private static final String COUNT = """
			select status, count(*) as amount from input_orders where dealer_id = :dealerId group by status
			""";

	private static final String ITEMS = """
			select i.order_id, i.product_id, i.quantity, i.unit_price_lkr, p.name, p.package_size,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta
			from input_order_items i
			    join input_products p on p.id = i.product_id
			    join units u on u.id = p.package_unit_id
			where i.order_id in (:orderIds)
			order by i.id
			""";

	private final JdbcClient jdbc;

	InputOrderQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * How many orders this dealer has in each status. A status without orders is left
	 * out.
	 */
	public Map<InputOrderStatus, Long> countReceived(long dealerId) {
		Map<InputOrderStatus, Long> counts = new EnumMap<>(InputOrderStatus.class);
		this.jdbc.sql(COUNT).param("dealerId", dealerId).query((row) -> {
			counts.put(InputOrderStatus.valueOf(row.getString("status")), row.getLong("amount"));
		});
		return counts;
	}

	/**
	 * The newest first.
	 * @param status null for all of them
	 */
	public List<OrderRow> findReceived(long dealerId, InputOrderStatus status, int size, long offset) {
		return this.jdbc.sql(PAGE)
			.param("dealerId", dealerId)
			.param("status", (status != null) ? status.name() : null)
			.param("size", size)
			.param("offset", offset)
			.query(InputOrderQueries::row)
			.list();
	}

	/** The order, when it is this dealer's. */
	public Optional<OrderRow> find(long orderId, long dealerId) {
		return find(FIND, orderId, dealerId);
	}

	/** The same, and nobody else can change it until the end of the transaction. */
	public Optional<InputOrder> lock(long orderId, long dealerId) {
		return find(FIND + " for update", orderId, dealerId).map(OrderRow::order);
	}

	/** The products by order ID. An enquiry without products is left out. */
	public Map<Long, List<ItemRow>> itemsOf(Collection<Long> orderIds) {
		Map<Long, List<ItemRow>> items = new HashMap<>();
		if (!orderIds.isEmpty()) {
			this.jdbc.sql(ITEMS).param("orderIds", orderIds).query((row) -> {
				items.computeIfAbsent(row.getLong("order_id"), (id) -> new ArrayList<>()).add(item(row));
			});
		}
		return items;
	}

	public void saveStatus(long orderId, InputOrderStatus status) {
		this.jdbc.sql("update input_orders set status = :status where id = :id")
			.param("id", orderId)
			.param("status", status.name())
			.update();
	}

	private Optional<OrderRow> find(String sql, long orderId, long dealerId) {
		return this.jdbc.sql(sql)
			.param("dealerId", dealerId)
			.param("id", orderId)
			.query(InputOrderQueries::row)
			.optional();
	}

	/** For every question that reads the columns of {@link #SELECT}. */
	static OrderRow row(ResultSet row, int number) throws SQLException {
		InputOrder order = new InputOrder(row.getLong("id"), row.getLong("dealer_id"), row.getLong("buyer_id"),
				InputOrderKind.valueOf(row.getString("kind")), InputOrderStatus.valueOf(row.getString("status")));
		String collection = row.getString("collection_preference");
		return new OrderRow(order, row.getBigDecimal("total_lkr"),
				(collection != null) ? CollectionPreference.valueOf(collection) : null, row.getString("message"),
				row.getTimestamp("created_at").toInstant());
	}

	private static ItemRow item(ResultSet row) throws SQLException {
		return new ItemRow(row.getLong("product_id"), row.getString("name"),
				ProductQueries.withoutZeros(row.getBigDecimal("package_size")),
				new TranslatedNames(row.getString("unit_en"), row.getString("unit_si"), row.getString("unit_ta")),
				row.getInt("quantity"), row.getBigDecimal("unit_price_lkr"));
	}

	/**
	 * An order with what the farmer wrote.
	 *
	 * @param total may be null for an enquiry
	 * @param collection null for an enquiry, and for an order from before ATC-082
	 * @param message may be null for an order
	 */
	public record OrderRow(InputOrder order, BigDecimal total, CollectionPreference collection, String message,
			Instant createdAt) {

	}

	/**
	 * One product of an order.
	 *
	 * @param quantity how many packages
	 * @param unitPrice the price of one package when the farmer ordered
	 */
	public record ItemRow(long productId, String name, BigDecimal packageSize, TranslatedNames packageUnit,
			int quantity, BigDecimal unitPrice) {

	}

}
