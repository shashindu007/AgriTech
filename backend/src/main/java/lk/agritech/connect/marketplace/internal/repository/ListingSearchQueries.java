package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.marketplace.internal.domain.DeliveryOption;
import lk.agritech.connect.marketplace.internal.domain.ListingFilter;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingSort;
import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Finds the listings buyers can see (ATC-057, ATC-058) and opens one of them (ATC-059),
 * with plain SQL. The SQL text is fixed and every value is a parameter. It never reads
 * the farmer, farm or plot.
 */
@Repository
public class ListingSearchQueries {

	/** A listing with the names of its crop, variety, grade, unit and district. */
	private static final String LISTINGS = """
			from produce_listings l
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			    left join quality_grades g on g.id = l.grade_id
			    join units u on u.id = l.unit_id
			    join districts d on d.id = l.district_id
			""";

	/** What buyers can see: published, with something left. */
	private static final String FOR_SALE = "where l.status = 'ACTIVE' and l.quantity_available > 0\n";

	/** What {@link #row} reads. */
	private static final String COLUMNS = """
			select l.id, l.farmer_id, l.listing_kind, l.quantity_available, l.ready_date, g.code,
			       case when l.min_order_qty > l.quantity_available then l.quantity_available
			            else l.min_order_qty end as min_order_qty,
			       l.asking_price_per_unit, l.delivery_option, u.kind as unit_kind,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       d.name_en as district_en, d.name_si as district_si, d.name_ta as district_ta
			""";

	private static final String ONE = COLUMNS + LISTINGS + FOR_SALE + "  and l.id = :id";

	/**
	 * {@code hit.exact}: every word is a part of a crop or variety name, in any language.
	 * {@code hit.close}: the same, but an English word may have a small typing mistake.
	 * With no words both are true. chr(8205) is the joiner that {@link SearchWords} also
	 * takes out. A filter that is null is not used.
	 */
	private static final String FROM = LISTINGS + """
			    cross join lateral (
			        select replace(normalize(concat_ws(' ', c.name_en, c.name_si, c.name_ta,
			                                           v.name, v.name_si, v.name_ta)), chr(8205), '') as all_names,
			               concat_ws(' ', c.name_en, v.name) as english
			    ) names
			    cross join lateral (
			        select coalesce(bool_and(names.all_names ilike word.pattern), true) as exact,
			               coalesce(bool_and(names.all_names ilike word.pattern
			                                 or word_similarity(word.maybe_wrong, names.english) >= 0.5), true) as close
			        from unnest(:patterns::text[], :similar::text[]) as word (pattern, maybe_wrong)
			    ) hit
			""" + FOR_SALE + """
			  and hit.close
			  and (cast(:cropId as integer) is null or l.crop_id = :cropId)
			  and (cast(:districtId as integer) is null or l.district_id = :districtId)
			  and (cast(:grade as varchar) is null or g.code = :grade)
			  and (cast(:kind as varchar) is null or l.listing_kind = :kind)
			  and (cast(:minKg as numeric) is null
			       or (u.kind = 'WEIGHT' and l.quantity_available * u.to_base_factor >= :minKg))
			  and (cast(:readyBy as date) is null or l.ready_date <= :readyBy)
			""";

	private static final String COUNT = "select count(*) " + FROM;

	private static final String PAGE = COLUMNS + FROM + """
			order by hit.exact desc,
			         case when :soonest then l.listing_kind = 'PLANNED' and l.ready_date < :today end,
			         case when :soonest then greatest(l.ready_date, cast(:today as date)) end,
			         l.created_at desc, l.id desc
			limit :size offset :offset
			""";

	private static final String CROPS = """
			select c.id, c.name_en, c.name_si, c.name_ta from crops c
			where exists (select 1 from produce_listings l
			              where l.crop_id = c.id and l.status = 'ACTIVE' and l.quantity_available > 0)
			order by c.name_en
			""";

	private static final String DISTRICTS = """
			select d.id, d.name_en, d.name_si, d.name_ta from districts d
			where exists (select 1 from produce_listings l
			              where l.district_id = d.id and l.status = 'ACTIVE' and l.quantity_available > 0)
			order by d.name_en
			""";

	private static final String GRADES = """
			select distinct g.code from quality_grades g
			where exists (select 1 from produce_listings l
			              where l.grade_id = g.id and l.status = 'ACTIVE' and l.quantity_available > 0)
			order by g.code
			""";

	private final JdbcClient jdbc;

	ListingSearchQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public long count(SearchWords words, ListingFilter filter) {
		return matching(COUNT, words, filter).query(Long.class).single();
	}

	/**
	 * Exact matches first, then in the chosen order.
	 * @param today for {@link ListingSort#SOONEST}: what was harvested before today is
	 * ready today, and planned produce with a ready date before today comes last
	 */
	public List<FoundListing> findPage(SearchWords words, ListingFilter filter, ListingSort sort, LocalDate today,
			int size, long offset) {
		return matching(PAGE, words, filter).param("soonest", sort == ListingSort.SOONEST)
			.param("today", today)
			.param("size", size)
			.param("offset", offset)
			.query(ListingSearchQueries::row)
			.list();
	}

	/** One listing, or empty when buyers cannot see it (any more). */
	public Optional<FoundListing> findForSale(long id) {
		return this.jdbc.sql(ONE).param("id", id).query(ListingSearchQueries::row).optional();
	}

	/** The crops that have an active listing. */
	public List<FilterChoice> crops() {
		return choices(CROPS);
	}

	/** The districts that have an active listing. */
	public List<FilterChoice> districts() {
		return choices(DISTRICTS);
	}

	/** The codes of the quality grades that have an active listing. */
	public List<String> grades() {
		return this.jdbc.sql(GRADES).query(String.class).list();
	}

	private List<FilterChoice> choices(String sql) {
		return this.jdbc.sql(sql)
			.query((row, number) -> new FilterChoice(row.getInt("id"), row.getString("name_en"),
					row.getString("name_si"), row.getString("name_ta")))
			.list();
	}

	private JdbcClient.StatementSpec matching(String sql, SearchWords words, ListingFilter filter) {
		return this.jdbc.sql(sql)
			.param("patterns", words.patterns().toArray(String[]::new))
			.param("similar", words.similar().toArray(String[]::new))
			.param("cropId", filter.cropId())
			.param("districtId", filter.districtId())
			.param("grade", filter.grade())
			.param("kind", (filter.kind() != null) ? filter.kind().name() : null)
			.param("minKg", filter.minKg())
			.param("readyBy", filter.readyBy());
	}

	private static FoundListing row(ResultSet row, int number) throws SQLException {
		String delivery = row.getString("delivery_option");
		return new FoundListing(row.getLong("id"), row.getLong("farmer_id"),
				ListingKind.valueOf(row.getString("listing_kind")), names(row, "crop"), names(row, "variety"),
				row.getString("code"), row.getBigDecimal("quantity_available"), row.getBigDecimal("min_order_qty"),
				names(row, "unit"), row.getString("unit_kind"), row.getObject("ready_date", LocalDate.class),
				names(row, "district"), row.getBigDecimal("asking_price_per_unit"),
				(delivery != null) ? DeliveryOption.valueOf(delivery) : null);
	}

	/** The names of a joined list item, or null when the listing has none. */
	private static TranslatedNames names(ResultSet row, String item) throws SQLException {
		String english = row.getString(item + "_en");
		return (english != null)
				? new TranslatedNames(english, row.getString(item + "_si"), row.getString(item + "_ta")) : null;
	}

	/** A crop or district to filter by. The Sinhala and Tamil names may be null. */
	public record FilterChoice(int id, String nameEn, String nameSi, String nameTa) {

	}

	/**
	 * A listing as buyers see it. Variety, grade and everything a farmer may add
	 * (ATC-055) may be null. When less than the minimum is left, a buyer may take all of
	 * it.
	 *
	 * @param farmerId only to look up the badge (ATC-060); never send it to a buyer
	 */
	public record FoundListing(long id, long farmerId, ListingKind kind, TranslatedNames crop, TranslatedNames variety,
			String gradeCode, BigDecimal quantityAvailable, BigDecimal minOrderQuantity, TranslatedNames unit,
			String unitKind, LocalDate readyDate, TranslatedNames district, BigDecimal askingPricePerUnit,
			DeliveryOption deliveryOption) {

	}

}
