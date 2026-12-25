package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.marketplace.internal.domain.OrderSide;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the orders that come from accepted offers (ATC-066, ATC-070, ATC-071,
 * ATC-074).
 */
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

	/** The farmer and the buyer of an order are never the same person (OWN_LISTING). */
	private static final String SELECT_MINE = """
			select o.*, case when o.farmer_id = :userId then 'FARMER' else 'BUYER' end as side,
			       case o.final_quantity_by when o.farmer_id then 'FARMER' when o.buyer_id then 'BUYER' end as final_side,
			       l.harvest_id, l.crop_cycle_id, u.kind as unit_kind,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       d.name_en as district_en, d.name_si as district_si, d.name_ta as district_ta
			from orders o
			    join produce_listings l on l.id = o.listing_id
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			    join units u on u.id = o.unit_id
			    join districts d on d.id = l.district_id
			where (o.farmer_id = :userId or o.buyer_id = :userId)
			""";

	private static final String FIND = SELECT_MINE + " and o.id = :id";

	private static final String LOCK = FIND + " for update of o";

	private static final String FIND_PAGE = SELECT_MINE + """
			 and (cast(:status as varchar) is null or o.status = :status)
			order by o.created_at desc, o.id desc
			limit :size offset :offset
			""";

	private static final String COUNT_MINE = """
			select status, count(*) as orders from orders
			where farmer_id = :userId or buyer_id = :userId
			group by status
			""";

	private static final String FIND_HISTORY = """
			select h.to_status, h.changed_at, h.note,
			       case h.changed_by when o.farmer_id then 'FARMER' when o.buyer_id then 'BUYER' end as side
			from order_status_history h
			    join orders o on o.id = h.order_id
			where h.order_id = :id
			order by h.id
			""";

	private static final String SAVE_STEP = """
			update orders set status = :status, collection_date = :date, updated_at = now() where id = :id
			""";

	private static final String SAVE_FINAL_QUANTITY = """
			update orders set final_quantity = :quantity, final_quantity_by = :userId, updated_at = now()
			where id = :id
			""";

	private static final String COMPLETE = """
			update orders set status = 'COMPLETED', total_amount_lkr = :total, completed_at = :completedAt,
			                  updated_at = now()
			where id = :id
			""";

	private static final String CANCEL = """
			update orders set status = 'CANCELLED', updated_at = now() where id = :id
			""";

	private static final String INSERT_STEP = """
			insert into order_status_history (order_id, from_status, to_status, changed_by, note)
			values (:id, :from, :to, :changedBy, :note)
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

	/** An order in which this user sells or buys. */
	public Optional<OrderRow> find(long orderId, long userId) {
		return one(FIND, orderId, userId);
	}

	/**
	 * The same order, as it is after everything that was running on it has finished. It
	 * cannot change until the transaction ends.
	 */
	public Optional<OrderRow> lock(long orderId, long userId) {
		return one(LOCK, orderId, userId);
	}

	private Optional<OrderRow> one(String sql, long orderId, long userId) {
		return this.jdbc.sql(sql).param("id", orderId).param("userId", userId).query(OrderQueries::order).optional();
	}

	/**
	 * The orders in which this user sells or buys, the newest first.
	 * @param status empty for all of them
	 */
	public List<OrderRow> findMine(long userId, OrderStatus status, int size, long offset) {
		return this.jdbc.sql(FIND_PAGE)
			.param("userId", userId)
			.param("status", (status != null) ? status.name() : null, Types.VARCHAR)
			.param("size", size)
			.param("offset", offset)
			.query(OrderQueries::order)
			.list();
	}

	/**
	 * How many orders this user has in each status. A status without orders is missing.
	 */
	public Map<OrderStatus, Long> countMine(long userId) {
		Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
		this.jdbc.sql(COUNT_MINE).param("userId", userId).query((row) -> {
			counts.put(OrderStatus.valueOf(row.getString("status")), row.getLong("orders"));
		});
		return counts;
	}

	/** Every step of an order, the oldest first. */
	public List<HistoryRow> findHistory(long orderId) {
		return this.jdbc.sql(FIND_HISTORY).param("id", orderId).query(OrderQueries::step).list();
	}

	/**
	 * Saves the new status and the collection date, and who did it. Call {@link #lock}
	 * first, and check that the step is allowed.
	 */
	public void saveStep(OrderRow order, OrderStatus status, LocalDate collectionDate, long changedBy) {
		this.jdbc.sql(SAVE_STEP)
			.param("id", order.id())
			.param("status", status.name())
			.param("date", collectionDate)
			.update();
		insertStep(order, status, changedBy, null);
	}

	/**
	 * Saves what one side says was handed over. The status and the total stay the same
	 * until the other side has confirmed. Call {@link #lock} first.
	 */
	public void saveFinalQuantity(OrderRow order, BigDecimal quantity, long userId) {
		this.jdbc.sql(SAVE_FINAL_QUANTITY)
			.param("id", order.id())
			.param("quantity", quantity)
			.param("userId", userId)
			.update();
	}

	/** Completes an order with its final quantity. Call {@link #lock} first. */
	public void complete(OrderRow order, BigDecimal total, long completedBy, Instant completedAt) {
		this.jdbc.sql(COMPLETE)
			.param("id", order.id())
			.param("total", total)
			.param("completedAt", completedAt.atOffset(ZoneOffset.UTC))
			.update();
		insertStep(order, OrderStatus.COMPLETED, completedBy, null);
	}

	/** Cancels an order, with the reason in its history. Call {@link #lock} first. */
	public void cancel(OrderRow order, String reason, long cancelledBy) {
		this.jdbc.sql(CANCEL).param("id", order.id()).update();
		insertStep(order, OrderStatus.CANCELLED, cancelledBy, reason);
	}

	private void insertStep(OrderRow order, OrderStatus status, long changedBy, String note) {
		this.jdbc.sql(INSERT_STEP)
			.param("id", order.id())
			.param("from", order.status().name())
			.param("to", status.name())
			.param("changedBy", changedBy)
			.param("note", note, Types.VARCHAR)
			.update();
	}

	private static OrderRow order(ResultSet row, int number) throws SQLException {
		return new OrderRow(row.getLong("id"), row.getLong("listing_id"), row.getLong("farmer_id"),
				row.getLong("buyer_id"), OrderSide.valueOf(row.getString("side")), ListingQueries.names(row, "crop"),
				ListingQueries.names(row, "variety"), ListingQueries.names(row, "district"),
				row.getBigDecimal("quantity"), ListingQueries.names(row, "unit"), row.getBigDecimal("unit_price_lkr"),
				row.getBigDecimal("total_amount_lkr"), row.getString("collection_terms"),
				row.getObject("collection_date", LocalDate.class), OrderStatus.valueOf(row.getString("status")),
				instant(row, "created_at"), instant(row, "completed_at"), row.getString("unit_kind"),
				row.getBigDecimal("final_quantity"), side(row, "final_side"), row.getObject("harvest_id", Long.class),
				row.getObject("crop_cycle_id", Long.class));
	}

	private static HistoryRow step(ResultSet row, int number) throws SQLException {
		return new HistoryRow(OrderStatus.valueOf(row.getString("to_status")), side(row, "side"),
				instant(row, "changed_at"), row.getString("note"));
	}

	private static OrderSide side(ResultSet row, String column) throws SQLException {
		String side = row.getString(column);
		return (side != null) ? OrderSide.valueOf(side) : null;
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
		return (time != null) ? time.toInstant() : null;
	}

	/**
	 * An order as one of its two people sees it. The variety, the terms, the collection
	 * date, the completion time, the final quantity with its side, the harvest and the
	 * crop cycle may be null.
	 *
	 * @param side whether the user sells or buys
	 * @param finalQuantityBy the side that entered the final quantity
	 */
	public record OrderRow(long id, long listingId, long farmerId, long buyerId, OrderSide side, TranslatedNames crop,
			TranslatedNames variety, TranslatedNames district, BigDecimal quantity, TranslatedNames unit,
			BigDecimal unitPrice, BigDecimal totalAmount, String collectionTerms, LocalDate collectionDate,
			OrderStatus status, Instant createdAt, Instant completedAt, String unitKind, BigDecimal finalQuantity,
			OrderSide finalQuantityBy, Long harvestId, Long cropCycleId) {

	}

	/** One step of an order. The side is null for somebody else; the note may be null. */
	public record HistoryRow(OrderStatus status, OrderSide changedBy, Instant changedAt, String note) {

	}

}
