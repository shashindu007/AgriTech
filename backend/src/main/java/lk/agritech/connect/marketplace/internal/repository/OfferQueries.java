package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.marketplace.internal.domain.OfferStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the offers of buyers (ATC-063 to ATC-067, ATC-073), with plain SQL.
 */
@Repository
public class OfferQueries {

	/**
	 * Only a listing that buyers can see. The share lock waits for a sale or an edit that
	 * is running, so the quantity is what is really left. Offers do not wait for each
	 * other.
	 */
	private static final String FIND_LISTING = """
			select l.farmer_id, l.quantity_available, u.kind,
			       case when l.min_order_qty > l.quantity_available then l.quantity_available
			            else l.min_order_qty end as min_order_qty,
			       u.name_en, u.name_si, u.name_ta
			from produce_listings l
			    join units u on u.id = l.unit_id
			where l.id = :id and l.status = 'ACTIVE' and l.quantity_available > 0
			for share of l
			""";

	private static final String EXPIRE_OLD = """
			update offers set status = 'EXPIRED', updated_at = now()
			where listing_id = :listingId and buyer_id = :buyerId and status = 'PENDING' and expires_at < now()
			returning id
			""";

	/**
	 * An answer, change or withdrawal at the same moment is finished first, and then this
	 * looks again if the offer is still open.
	 */
	private static final String EXPIRE_OVER = """
			update offers set status = 'EXPIRED', updated_at = now()
			where status = 'PENDING' and expires_at < now()
			returning id
			""";

	/**
	 * Returns no ID when the buyer already has an open offer on the listing, also when
	 * two are sent at the same moment (unique index offers_one_pending_uk).
	 */
	private static final String INSERT = """
			insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, notes)
			values (:listingId, :buyerId, :price, :quantity, :total, :expiresAt, :notes)
			on conflict (listing_id, buyer_id) where status = 'PENDING' do nothing
			returning id
			""";

	private static final String INSERT_REVISION = """
			insert into offer_revisions (offer_id, revision_no, price_per_unit, quantity, expires_at, notes, changed_by)
			select id, revision_no, price_per_unit, quantity, expires_at, notes, :changedBy from offers where id = :id
			""";

	private static final String SELECT_OFFER = """
			select o.id, o.listing_id, l.farmer_id, o.buyer_id, o.price_per_unit, o.quantity, o.total_value,
			       o.expires_at, o.notes, u.name_en, u.name_si, u.name_ta, o.status, o.revision_no,
			       o.status = 'PENDING' and o.expires_at >= now() as open
			from offers o
			    join produce_listings l on l.id = o.listing_id
			    join units u on u.id = l.unit_id
			""";

	private static final String FIND = SELECT_OFFER + "where o.buyer_id = :buyerId";

	private static final String FIND_ONE = FIND + " and o.id = :id";

	private static final String LOCK = FIND_ONE + " for update of o";

	private static final String FIND_OPEN = FIND
			+ " and o.listing_id = :listingId and o.status = 'PENDING' and o.expires_at >= now()";

	private static final String FIND_ENDING = SELECT_OFFER
			+ "where o.status = 'PENDING' and o.expires_at >= now() and o.expires_at <= :until order by o.id";

	private static final String FIND_ON_LISTING_OF = SELECT_OFFER + "where l.farmer_id = :farmerId and o.id = :id";

	private static final String LOCK_ON_LISTING_OF = FIND_ON_LISTING_OF + " for update of o";

	/**
	 * Changes nothing when the offer was closed in the meantime: an answer of the farmer
	 * or a withdrawal at the same moment is finished first, and then this looks again.
	 */
	private static final String CHANGE = """
			update offers set price_per_unit = :price, quantity = :quantity, total_value = :total,
			                  expires_at = :expiresAt, notes = :notes, revision_no = revision_no + 1, updated_at = now()
			where id = :id and status = 'PENDING' and expires_at >= now()
			""";

	private static final String WITHDRAW = """
			update offers set status = 'WITHDRAWN', updated_at = now()
			where id = :id and status = 'PENDING' and expires_at >= now()
			""";

	private static final String END_ON_LISTINGS_OF = """
			update offers o set status = 'REJECTED', updated_at = now()
			from produce_listings l
			where l.id = o.listing_id and l.farmer_id = :id and o.status = 'PENDING' and o.expires_at >= now()
			returning o.id, o.listing_id, l.farmer_id, o.buyer_id
			""";

	private static final String END_ON_LISTING = """
			update offers o set status = 'REJECTED', updated_at = now()
			from produce_listings l
			where l.id = o.listing_id and l.id = :id and o.status = 'PENDING' and o.expires_at >= now()
			returning o.id, o.listing_id, l.farmer_id, o.buyer_id
			""";

	private static final String WITHDRAW_ALL = """
			update offers o set status = 'WITHDRAWN', updated_at = now()
			from produce_listings l
			where l.id = o.listing_id and o.buyer_id = :id and o.status = 'PENDING' and o.expires_at >= now()
			returning o.id, o.listing_id, l.farmer_id, o.buyer_id
			""";

	/**
	 * An offer whose time is over is expired for the buyer, also before the job for
	 * expired offers has run (ATC-067). The list and the counts both use this.
	 */
	private static final String STATUS_NOW = """
			case when o.status = 'PENDING' and o.expires_at < now() then 'EXPIRED' else o.status end
			""";

	private static final String COUNT_MINE = "select " + STATUS_NOW + """
			    as status_now, count(*) as offers
			from offers o
			where o.buyer_id = :buyerId
			group by status_now
			""";

	/** Offers on every listing, also when it is not for sale any more. */
	private static final String FIND_MINE = """
			select o.id, o.listing_id, o.price_per_unit, o.quantity, o.total_value, o.expires_at, o.notes,
			       o.status = 'PENDING' and o.expires_at >= now()
			           and o.expires_at < now() + interval '24 hours' as ends_soon,
			       l.status = 'ACTIVE' and l.quantity_available > 0 as for_sale,
			       exists (select 1 from offers p
			               where p.listing_id = o.listing_id and p.buyer_id = o.buyer_id
			                 and p.status = 'PENDING' and p.expires_at >= now()) as has_open,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       d.name_en as district_en, d.name_si as district_si, d.name_ta as district_ta
			from offers o
			    join produce_listings l on l.id = o.listing_id
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			    join units u on u.id = l.unit_id
			    join districts d on d.id = l.district_id
			where o.buyer_id = :buyerId and :status =
			""" + STATUS_NOW + """
			order by o.created_at desc, o.id desc
			limit :size offset :offset
			""";

	private static final String ANSWER = "update offers set status = :status, updated_at = now() where id = :id";

	/** Closed offers are counted too, so an offer keeps its number when others close. */
	private static final String FIND_RECEIVED = """
			select id, number, price_per_unit, quantity, total_value, expires_at, notes, revision_no, buyer_id
			from (select o.*, row_number() over (order by o.id) as number from offers o where o.listing_id = :listingId)
			where status = 'PENDING' and expires_at >= now()
			order by total_value desc, id
			""";

	private final JdbcClient jdbc;

	OfferQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The listing, when it is for sale now. It cannot change until the transaction ends.
	 */
	public Optional<ListingForOffer> findListing(long listingId) {
		return this.jdbc.sql(FIND_LISTING).param("id", listingId).query(OfferQueries::listing).optional();
	}

	/**
	 * Closes the buyer's own offer on this listing when its time is over, so the buyer
	 * can send a new one before {@link #expireOver} has run.
	 * @return the IDs of the closed offers
	 */
	public List<Long> expireOld(long listingId, long buyerId) {
		return this.jdbc.sql(EXPIRE_OLD)
			.param("listingId", listingId)
			.param("buyerId", buyerId)
			.query(Long.class)
			.list();
	}

	/**
	 * Closes every open offer whose time is over (ATC-067).
	 * @return the IDs of the closed offers
	 */
	public List<Long> expireOver() {
		return this.jdbc.sql(EXPIRE_OVER).query(Long.class).list();
	}

	/** The open offers that end at this time or before it. */
	public List<OfferRow> findEndingUntil(Instant until) {
		return this.jdbc.sql(FIND_ENDING)
			.param("until", until.atOffset(ZoneOffset.UTC))
			.query(OfferQueries::offer)
			.list();
	}

	/**
	 * Saves the offer and its first version.
	 * @return the ID of the new offer, or empty when the buyer already has an open offer
	 * on this listing
	 */
	public Optional<Long> insert(NewOffer offer) {
		Optional<Long> id = this.jdbc.sql(INSERT)
			.param("listingId", offer.listingId())
			.param("buyerId", offer.buyerId())
			.param("price", offer.pricePerUnit())
			.param("quantity", offer.quantity())
			.param("total", offer.totalValue())
			.param("expiresAt", offer.expiresAt().atOffset(ZoneOffset.UTC))
			.param("notes", offer.notes(), Types.VARCHAR)
			.query(Long.class)
			.optional();
		id.ifPresent((offerId) -> saveVersion(offerId, offer.buyerId()));
		return id;
	}

	/** An offer of this buyer, open or closed. */
	public Optional<OfferRow> find(long offerId, long buyerId) {
		return this.jdbc.sql(FIND_ONE)
			.param("id", offerId)
			.param("buyerId", buyerId)
			.query(OfferQueries::offer)
			.optional();
	}

	/**
	 * The same offer, as it is after everything that was running on it has finished. It
	 * cannot change until the transaction ends. Lock the listing first.
	 */
	public OfferRow lock(long offerId, long buyerId) {
		return this.jdbc.sql(LOCK).param("id", offerId).param("buyerId", buyerId).query(OfferQueries::offer).single();
	}

	/** The open offer of this buyer on a listing. There is one at most. */
	public Optional<OfferRow> findOpen(long listingId, long buyerId) {
		return this.jdbc.sql(FIND_OPEN)
			.param("listingId", listingId)
			.param("buyerId", buyerId)
			.query(OfferQueries::offer)
			.optional();
	}

	/** The open offers of all buyers on a listing, the highest total first. */
	public List<ReceivedOffer> findReceived(long listingId) {
		return this.jdbc.sql(FIND_RECEIVED).param("listingId", listingId).query(OfferQueries::received).list();
	}

	/**
	 * How many offers this buyer has in each status. A status without offers is left out.
	 */
	public Map<OfferStatus, Long> countMine(long buyerId) {
		Map<OfferStatus, Long> counts = new EnumMap<>(OfferStatus.class);
		this.jdbc.sql(COUNT_MINE).param("buyerId", buyerId).query((row) -> {
			counts.put(OfferStatus.valueOf(row.getString("status_now")), row.getLong("offers"));
		});
		return counts;
	}

	/** One page of this buyer's offers in a status, the newest first. */
	public List<MyOfferRow> findMine(long buyerId, OfferStatus status, int size, long offset) {
		return this.jdbc.sql(FIND_MINE)
			.param("buyerId", buyerId)
			.param("status", status.name())
			.param("size", size)
			.param("offset", offset)
			.query((row, number) -> new MyOfferRow(row.getLong("id"), row.getLong("listing_id"), names(row, "crop"),
					names(row, "variety"), names(row, "district"), row.getBigDecimal("price_per_unit"),
					row.getBigDecimal("quantity"), names(row, "unit"), row.getBigDecimal("total_value"),
					row.getObject("expires_at", OffsetDateTime.class).toInstant(), row.getString("notes"), status,
					row.getBoolean("ends_soon"), row.getBoolean("for_sale"), row.getBoolean("has_open")))
			.list();
	}

	/**
	 * Saves new values and keeps them as the next version.
	 * @return false when the offer is not open any more; then nothing is saved
	 */
	public boolean change(long offerId, NewOffer offer) {
		boolean changed = this.jdbc.sql(CHANGE)
			.param("id", offerId)
			.param("price", offer.pricePerUnit())
			.param("quantity", offer.quantity())
			.param("total", offer.totalValue())
			.param("expiresAt", offer.expiresAt().atOffset(ZoneOffset.UTC))
			.param("notes", offer.notes(), Types.VARCHAR)
			.update() == 1;
		if (changed) {
			saveVersion(offerId, offer.buyerId());
		}
		return changed;
	}

	/**
	 * Takes the offer back.
	 * @return false when the offer is not open any more
	 */
	public boolean withdraw(long offerId) {
		return this.jdbc.sql(WITHDRAW).param("id", offerId).update() == 1;
	}

	/** Ends the open offers on every listing of this farmer (ATC-092). */
	public List<EndedOffer> endOnListingsOf(long farmerId) {
		return end(END_ON_LISTINGS_OF, farmerId);
	}

	/** Ends every open offer on one listing (ATC-093). Lock the listing first. */
	public List<EndedOffer> endOnListing(long listingId) {
		return end(END_ON_LISTING, listingId);
	}

	/** Takes back every open offer of this buyer (ATC-092). */
	public List<EndedOffer> withdrawAll(long buyerId) {
		return end(WITHDRAW_ALL, buyerId);
	}

	private List<EndedOffer> end(String sql, long id) {
		return this.jdbc.sql(sql)
			.param("id", id)
			.query((row, number) -> new EndedOffer(row.getLong("id"), row.getLong("listing_id"),
					row.getLong("farmer_id"), row.getLong("buyer_id")))
			.list();
	}

	/** An offer on one of this farmer's listings, open or closed. */
	public Optional<OfferRow> findOnListingOf(long farmerId, long offerId) {
		return onListingOf(FIND_ON_LISTING_OF, farmerId, offerId);
	}

	/**
	 * The same offer, as it is after everything that was running on it has finished. It
	 * cannot change until the transaction ends. When the listing is locked too, lock it
	 * first.
	 */
	public Optional<OfferRow> lockOnListingOf(long farmerId, long offerId) {
		return onListingOf(LOCK_ON_LISTING_OF, farmerId, offerId);
	}

	private Optional<OfferRow> onListingOf(String sql, long farmerId, long offerId) {
		return this.jdbc.sql(sql)
			.param("farmerId", farmerId)
			.param("id", offerId)
			.query(OfferQueries::offer)
			.optional();
	}

	/**
	 * Saves the farmer's answer. Call {@link #lockOnListingOf} first, and check that the
	 * offer is open.
	 */
	public void answer(long offerId, OfferStatus status) {
		this.jdbc.sql(ANSWER).param("id", offerId).param("status", status.name()).update();
	}

	private void saveVersion(long offerId, long changedBy) {
		this.jdbc.sql(INSERT_REVISION).param("id", offerId).param("changedBy", changedBy).update();
	}

	private static ListingForOffer listing(ResultSet row, int number) throws SQLException {
		return new ListingForOffer(row.getLong("farmer_id"), row.getBigDecimal("quantity_available"),
				row.getBigDecimal("min_order_qty"), row.getString("kind"), unit(row));
	}

	private static OfferRow offer(ResultSet row, int number) throws SQLException {
		return new OfferRow(row.getLong("id"), row.getLong("listing_id"), row.getLong("farmer_id"),
				row.getLong("buyer_id"), row.getBigDecimal("price_per_unit"), row.getBigDecimal("quantity"), unit(row),
				row.getBigDecimal("total_value"), row.getObject("expires_at", OffsetDateTime.class).toInstant(),
				row.getString("notes"), OfferStatus.valueOf(row.getString("status")), row.getInt("revision_no"),
				row.getBoolean("open"));
	}

	private static ReceivedOffer received(ResultSet row, int number) throws SQLException {
		return new ReceivedOffer(row.getLong("id"), row.getInt("number"), row.getBigDecimal("price_per_unit"),
				row.getBigDecimal("quantity"), row.getBigDecimal("total_value"),
				row.getObject("expires_at", OffsetDateTime.class).toInstant(), row.getString("notes"),
				row.getInt("revision_no"), row.getLong("buyer_id"));
	}

	private static TranslatedNames unit(ResultSet row) throws SQLException {
		return new TranslatedNames(row.getString("name_en"), row.getString("name_si"), row.getString("name_ta"));
	}

	/** The names of a joined list item, or null when the listing has none. */
	private static TranslatedNames names(ResultSet row, String item) throws SQLException {
		String english = row.getString(item + "_en");
		return (english != null)
				? new TranslatedNames(english, row.getString(item + "_si"), row.getString(item + "_ta")) : null;
	}

	/** What the checks of an offer need. The minimum quantity may be null. */
	public record ListingForOffer(long farmerId, BigDecimal quantityAvailable, BigDecimal minOrderQuantity,
			String unitKind, TranslatedNames unit) {

	}

	/**
	 * A saved offer. The notes may be null.
	 *
	 * @param open whether it waits for the farmer and its time is not over
	 */
	public record OfferRow(long id, long listingId, long farmerId, long buyerId, BigDecimal pricePerUnit,
			BigDecimal quantity, TranslatedNames unit, BigDecimal totalValue, Instant expiresAt, String notes,
			OfferStatus status, int revisionNo, boolean open) {

	}

	/**
	 * An offer in the buyer's own list, with what it is about. The variety and the notes
	 * may be null.
	 *
	 * @param endsSoon whether it is open and its time is over in less than 24 hours
	 * @param listingForSale whether buyers can still see the listing
	 * @param hasOpenOffer whether the buyer has an open offer on the listing, this one or
	 * a newer one
	 */
	public record MyOfferRow(long id, long listingId, TranslatedNames crop, TranslatedNames variety,
			TranslatedNames district, BigDecimal pricePerUnit, BigDecimal quantity, TranslatedNames unit,
			BigDecimal totalValue, Instant expiresAt, String notes, OfferStatus status, boolean endsSoon,
			boolean listingForSale, boolean hasOpenOffer) {

	}

	/**
	 * An open offer on a listing, without the buyer. The notes may be null.
	 *
	 * @param number 1 for the first offer on the listing, also when that one is closed
	 */
	public record ReceivedOffer(long id, int number, BigDecimal pricePerUnit, BigDecimal quantity,
			BigDecimal totalValue, Instant expiresAt, String notes, int revisionNo, long buyerId) {

	}

	/** An offer to save. The notes may be null. */
	public record NewOffer(long listingId, long buyerId, BigDecimal pricePerUnit, BigDecimal quantity,
			BigDecimal totalValue, Instant expiresAt, String notes) {

	}

	/** An open offer that was just ended, and who takes part in it. */
	public record EndedOffer(long id, long listingId, long farmerId, long buyerId) {

	}

}
