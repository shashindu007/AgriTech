package lk.agritech.connect.marketplace.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.SearchWords;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Finds the listings buyers can see (ATC-057), with plain SQL. The SQL text is fixed and
 * every value is a parameter. It never reads the farmer, farm or plot.
 */
@Repository
public class ListingSearchQueries {

	/**
	 * {@code hit.exact}: every word is a part of a crop or variety name, in any language.
	 * {@code hit.close}: the same, but an English word may have a small typing mistake.
	 * With no words both are true. chr(8205) is the joiner that {@link SearchWords} also
	 * takes out.
	 */
	private static final String FROM = """
			from produce_listings l
			    join crops c on c.id = l.crop_id
			    left join crop_varieties v on v.id = l.variety_id
			    left join quality_grades g on g.id = l.grade_id
			    join units u on u.id = l.unit_id
			    join districts d on d.id = l.district_id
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
			where l.status = 'ACTIVE' and l.quantity_available > 0 and hit.close
			""";

	private static final String COUNT = "select count(*) " + FROM;

	private static final String PAGE = """
			select l.id, l.listing_kind, l.quantity_available, l.ready_date, g.code,
			       c.name_en as crop_en, c.name_si as crop_si, c.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       d.name_en as district_en, d.name_si as district_si, d.name_ta as district_ta
			""" + FROM + """
			order by hit.exact desc, l.created_at desc, l.id desc
			limit :size offset :offset
			""";

	private final JdbcClient jdbc;

	ListingSearchQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public long count(SearchWords words) {
		return withWords(COUNT, words).query(Long.class).single();
	}

	/** Exact matches first, then the newest. */
	public List<FoundListing> findPage(SearchWords words, int size, long offset) {
		return withWords(PAGE, words).param("size", size)
			.param("offset", offset)
			.query(ListingSearchQueries::row)
			.list();
	}

	private JdbcClient.StatementSpec withWords(String sql, SearchWords words) {
		return this.jdbc.sql(sql)
			.param("patterns", words.patterns().toArray(String[]::new))
			.param("similar", words.similar().toArray(String[]::new));
	}

	private static FoundListing row(ResultSet row, int number) throws SQLException {
		return new FoundListing(row.getLong("id"), ListingKind.valueOf(row.getString("listing_kind")),
				names(row, "crop"), names(row, "variety"), row.getString("code"),
				row.getBigDecimal("quantity_available"), names(row, "unit"),
				row.getObject("ready_date", LocalDate.class), names(row, "district"));
	}

	/** The names of a joined list item, or null when the listing has none. */
	private static TranslatedNames names(ResultSet row, String item) throws SQLException {
		String english = row.getString(item + "_en");
		return (english != null)
				? new TranslatedNames(english, row.getString(item + "_si"), row.getString(item + "_ta")) : null;
	}

	/** A listing as buyers see it. The variety and grade may be null. */
	public record FoundListing(long id, ListingKind kind, TranslatedNames crop, TranslatedNames variety,
			String gradeCode, BigDecimal quantityAvailable, TranslatedNames unit, LocalDate readyDate,
			TranslatedNames district) {

	}

}
