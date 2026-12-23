package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Database work for the offers of buyers (ATC-063), with plain SQL. */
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
	 * can send a new one before the job for expired offers has run (ATC-067).
	 */
	public void expireOld(long listingId, long buyerId) {
		this.jdbc.sql(EXPIRE_OLD).param("listingId", listingId).param("buyerId", buyerId).update();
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

	private void saveVersion(long offerId, long changedBy) {
		this.jdbc.sql(INSERT_REVISION).param("id", offerId).param("changedBy", changedBy).update();
	}

	private static ListingForOffer listing(ResultSet row, int number) throws SQLException {
		return new ListingForOffer(row.getLong("farmer_id"), row.getBigDecimal("quantity_available"),
				row.getBigDecimal("min_order_qty"), row.getString("kind"),
				new TranslatedNames(row.getString("name_en"), row.getString("name_si"), row.getString("name_ta")));
	}

	/** What the checks of an offer need. The minimum quantity may be null. */
	public record ListingForOffer(long farmerId, BigDecimal quantityAvailable, BigDecimal minOrderQuantity,
			String unitKind, TranslatedNames unit) {

	}

	/** An offer to save. The notes may be null. */
	public record NewOffer(long listingId, long buyerId, BigDecimal pricePerUnit, BigDecimal quantity,
			BigDecimal totalValue, Instant expiresAt, String notes) {

	}

}
