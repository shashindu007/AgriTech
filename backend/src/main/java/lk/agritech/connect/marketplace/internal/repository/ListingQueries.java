package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.marketplace.ModeratedStatus;
import lk.agritech.connect.marketplace.internal.domain.DeliveryOption;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingOptions;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for produce listings (ATC-054), with plain SQL. It joins only the shared
 * lists for their names (crops, varieties, grades, units, districts).
 */
@Repository
public class ListingQueries {

	private static final String SELECT_LISTINGS = """
			select l.id, l.listing_kind, l.crop_id, l.quantity_total, l.quantity_available, l.ready_date, l.status,
			       l.version, l.harvest_id, l.crop_cycle_id, l.unit_id, u.kind as unit_kind, g.code,
			       l.asking_price_per_unit, l.min_order_qty, l.delivery_option,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       d.name_en as district_en, d.name_si as district_si, d.name_ta as district_ta
			from produce_listings l
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			    left join quality_grades g on g.id = l.grade_id
			    join units u on u.id = l.unit_id
			    join districts d on d.id = l.district_id
			where l.farmer_id = :farmerId
			""";

	private static final String LIST = SELECT_LISTINGS + "order by l.created_at desc, l.id desc";

	private static final String FIND = SELECT_LISTINGS + "and l.id = :id";

	/** Two changes to one listing wait for each other. */
	private static final String FIND_FOR_UPDATE = FIND + " for update of l";

	private static final String FIND_CROP = """
			select c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta
			from produce_listings l join crops c on c.id = l.crop_id
			where l.id = :id
			""";

	private static final String FIND_SELLER = """
			select farmer_id from produce_listings where id = :id and status = 'ACTIVE'
			""";

	private static final String SELECT_FOR_MODERATION = """
			select l.id, l.farmer_id, l.quantity_available, l.asking_price_per_unit, l.status,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       d.name_en as district_en, d.name_si as district_si, d.name_ta as district_ta,
			       array(select p.file_id from listing_photos p where p.listing_id = l.id
			             order by p.sort_order) as photo_ids
			from produce_listings l
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			    join units u on u.id = l.unit_id
			    join districts d on d.id = l.district_id
			""";

	private static final String FIND_FOR_MODERATION = SELECT_FOR_MODERATION + "where l.id in (:ids)";

	/**
	 * Every word is a part of a crop or variety name, in any language. chr(8205) is the
	 * joiner that {@link SearchWords} also takes out.
	 */
	private static final String MATCHING = """
			where l.status = :status and not exists (
			    select 1 from unnest(:patterns::text[]) as word (pattern)
			    where replace(normalize(concat_ws(' ', c.name_en, c.name_si, c.name_ta,
			                                      v.name, v.name_si, v.name_ta)), chr(8205), '')
			          not ilike word.pattern)
			""";

	private static final String SEARCH_FOR_MODERATION = SELECT_FOR_MODERATION + MATCHING
			+ "order by l.created_at desc, l.id desc limit :limit offset :offset";

	private static final String COUNT_FOR_MODERATION = """
			select count(*) from produce_listings l
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			""" + MATCHING;

	private static final String LOCK_STATUS = """
			select status from produce_listings where id = :id for update
			""";

	private static final String PAUSE_ALL = """
			update produce_listings set status = 'PAUSED', version = version + 1, updated_at = now()
			where farmer_id = :farmerId and status = 'ACTIVE'
			""";

	private static final String UPDATE = """
			update produce_listings
			set quantity_total = :total, quantity_available = :available, ready_date = :readyDate,
			    asking_price_per_unit = :askingPrice, min_order_qty = :minimum, delivery_option = :delivery,
			    version = version + 1, updated_at = now()
			where id = :id
			""";

	private static final String UPDATE_STATUS = """
			update produce_listings set status = :status, version = version + 1, updated_at = now() where id = :id
			""";

	/** The last part makes the listing sold out in the same statement (ATC-061). */
	private static final String SELL = """
			update produce_listings
			set quantity_available = quantity_available - :quantity,
			    status = case when quantity_available = :quantity then 'SOLD_OUT' else status end,
			    version = version + 1, updated_at = now()
			where id = :id
			""";

	private static final String PUT_BACK = """
			update produce_listings
			set quantity_available = quantity_available + :quantity, status = :status,
			    version = version + 1, updated_at = now()
			where id = :id
			""";

	/** A new listing is a draft, and nothing of it is sold. */
	private static final String INSERT = """
			insert into produce_listings (farmer_id, listing_kind, harvest_id, crop_cycle_id, crop_id, variety_id,
			                              grade_id, quantity_total, quantity_available, unit_id, ready_date, district_id,
			                              asking_price_per_unit, min_order_qty, delivery_option)
			values (:farmerId, :kind, :harvestId, :cycleId, :cropId, :varietyId,
			        :gradeId, :quantity, :quantity, :unitId, :readyDate, :districtId,
			        :askingPrice, :minimum, :delivery)
			returning id
			""";

	private final JdbcClient jdbc;

	ListingQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The farmer's listings, the newest first. */
	public List<ListingRow> list(long farmerId) {
		return this.jdbc.sql(LIST).param("farmerId", farmerId).query(ListingQueries::row).list();
	}

	public ListingRow get(long listingId, long farmerId) {
		return find(listingId, farmerId).orElseThrow();
	}

	/** The listing, when it is this farmer's. */
	public Optional<ListingRow> find(long listingId, long farmerId) {
		return this.jdbc.sql(FIND)
			.param("farmerId", farmerId)
			.param("id", listingId)
			.query(ListingQueries::row)
			.optional();
	}

	/**
	 * The farmer's listing, locked until the end of the transaction.
	 */
	public Optional<ListingRow> findForUpdate(long listingId, long farmerId) {
		return this.jdbc.sql(FIND_FOR_UPDATE)
			.param("farmerId", farmerId)
			.param("id", listingId)
			.query(ListingQueries::row)
			.optional();
	}

	/**
	 * @return the farmer of the listing, when buyers can see it
	 */
	public Optional<Long> findSellerOfActive(long listingId) {
		return this.jdbc.sql(FIND_SELLER).param("id", listingId).query(Long.class).optional();
	}

	/** The crop of a listing, also when buyers cannot see the listing now. */
	public TranslatedNames findCrop(long listingId) {
		return this.jdbc.sql(FIND_CROP).param("id", listingId).query((row, number) -> names(row, "crop")).single();
	}

	/** Call {@link #findForUpdate} first: it checks the farmer and locks the listing. */
	public void update(long listingId, BigDecimal total, BigDecimal available, LocalDate readyDate,
			ListingOptions options) {
		withOptions(this.jdbc.sql(UPDATE), options).param("id", listingId)
			.param("total", total)
			.param("available", available)
			.param("readyDate", readyDate)
			.update();
	}

	/** Listings of any farmer, for administrators. The caller gives at least one ID. */
	public List<ModeratedListing> findForModeration(Collection<Long> ids) {
		return this.jdbc.sql(FIND_FOR_MODERATION).param("ids", ids).query(ListingQueries::moderated).list();
	}

	/** Listings of all farmers in a status, the newest first (ATC-093). */
	public List<ModeratedListing> searchForModeration(ModeratedStatus status, SearchWords words, int limit,
			long offset) {
		return matching(SEARCH_FOR_MODERATION, status, words).param("limit", limit)
			.param("offset", offset)
			.query(ListingQueries::moderated)
			.list();
	}

	public long countForModeration(ModeratedStatus status, SearchWords words) {
		return matching(COUNT_FOR_MODERATION, status, words).query(Long.class).single();
	}

	private JdbcClient.StatementSpec matching(String sql, ModeratedStatus status, SearchWords words) {
		return this.jdbc.sql(sql)
			.param("status", status.name())
			.param("patterns", words.patterns().toArray(String[]::new));
	}

	/** The status of any listing, which is locked until the end of the transaction. */
	public Optional<ListingStatus> lockStatus(long listingId) {
		return this.jdbc.sql(LOCK_STATUS)
			.param("id", listingId)
			.query(String.class)
			.optional()
			.map(ListingStatus::valueOf);
	}

	/**
	 * Takes everything of this farmer off the market; the farmer can publish it again.
	 */
	public void pauseAll(long farmerId) {
		this.jdbc.sql(PAUSE_ALL).param("farmerId", farmerId).update();
	}

	/** Lock the listing first. */
	public void updateStatus(long listingId, ListingStatus status) {
		this.jdbc.sql(UPDATE_STATUS).param("id", listingId).param("status", status.name()).update();
	}

	/** Call {@link #findForUpdate} first, and check that enough is left. */
	public void sell(long listingId, BigDecimal quantity) {
		this.jdbc.sql(SELL).param("id", listingId).param("quantity", quantity).update();
	}

	/** The opposite of {@link #sell}. Call {@link #findForUpdate} first. */
	public void putBack(long listingId, BigDecimal quantity, ListingStatus status) {
		this.jdbc.sql(PUT_BACK)
			.param("id", listingId)
			.param("quantity", quantity)
			.param("status", status.name())
			.update();
	}

	/**
	 * @return the ID of the new listing
	 */
	public long insert(long farmerId, NewListing listing) {
		return withOptions(this.jdbc.sql(INSERT), listing.options()).param("farmerId", farmerId)
			.param("kind", listing.kind().name())
			.param("harvestId", listing.harvestId(), Types.BIGINT)
			.param("cycleId", listing.cropCycleId(), Types.BIGINT)
			.param("cropId", listing.cropId())
			.param("varietyId", listing.varietyId(), Types.INTEGER)
			.param("gradeId", listing.gradeId(), Types.INTEGER)
			.param("quantity", listing.quantity())
			.param("unitId", listing.unitId())
			.param("readyDate", listing.readyDate())
			.param("districtId", listing.districtId())
			.query(Long.class)
			.single();
	}

	private static JdbcClient.StatementSpec withOptions(JdbcClient.StatementSpec statement, ListingOptions options) {
		DeliveryOption delivery = options.deliveryOption();
		return statement.param("askingPrice", options.askingPricePerUnit(), Types.NUMERIC)
			.param("minimum", options.minOrderQuantity(), Types.NUMERIC)
			.param("delivery", (delivery != null) ? delivery.name() : null, Types.VARCHAR);
	}

	private static ListingOptions options(ResultSet row) throws SQLException {
		String delivery = row.getString("delivery_option");
		return new ListingOptions(row.getBigDecimal("asking_price_per_unit"), row.getBigDecimal("min_order_qty"),
				(delivery != null) ? DeliveryOption.valueOf(delivery) : null);
	}

	private static ModeratedListing moderated(ResultSet row, int number) throws SQLException {
		return new ModeratedListing(row.getLong("id"), row.getLong("farmer_id"), names(row, "crop"),
				names(row, "variety"), names(row, "district"), row.getBigDecimal("quantity_available"),
				names(row, "unit"), row.getBigDecimal("asking_price_per_unit"), row.getString("status"),
				List.of((Long[]) row.getArray("photo_ids").getArray()));
	}

	private static ListingRow row(ResultSet row, int number) throws SQLException {
		return new ListingRow(row.getLong("id"), ListingKind.valueOf(row.getString("listing_kind")),
				row.getObject("harvest_id", Long.class), row.getObject("crop_cycle_id", Long.class),
				row.getInt("crop_id"), names(row, "crop"), names(row, "variety"), row.getString("code"),
				row.getBigDecimal("quantity_total"), row.getBigDecimal("quantity_available"), row.getShort("unit_id"),
				row.getString("unit_kind"), names(row, "unit"), row.getObject("ready_date", LocalDate.class),
				names(row, "district"), options(row), ListingStatus.valueOf(row.getString("status")),
				row.getInt("version"));
	}

	/** The names of a joined list item, or null when the listing has none. */
	static TranslatedNames names(ResultSet row, String item) throws SQLException {
		String english = row.getString(item + "_en");
		return (english != null)
				? new TranslatedNames(english, row.getString(item + "_si"), row.getString(item + "_ta")) : null;
	}

	/**
	 * A listing to save. It has a harvest or a crop cycle, never both. The variety and
	 * grade may be null.
	 */
	public record NewListing(ListingKind kind, Long harvestId, Long cropCycleId, int cropId, Integer varietyId,
			Integer gradeId, BigDecimal quantity, short unitId, LocalDate readyDate, short districtId,
			ListingOptions options) {

	}

	/**
	 * A saved listing with the names the screen shows. A planned one has a crop cycle and
	 * no harvest.
	 */
	public record ListingRow(long id, ListingKind kind, Long harvestId, Long cropCycleId, int cropId,
			TranslatedNames crop, TranslatedNames variety, String gradeCode, BigDecimal quantityTotal,
			BigDecimal quantityAvailable, short unitId, String unitKind, TranslatedNames unit, LocalDate readyDate,
			TranslatedNames district, ListingOptions options, ListingStatus status, int version) {

	}

}
