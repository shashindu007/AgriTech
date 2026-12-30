package lk.agritech.connect.inputshop.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.inputshop.internal.domain.ProductFilter;
import lk.agritech.connect.inputshop.internal.domain.StockStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * Finds the products farmers can see (ATC-080), with plain SQL. The SQL text is fixed and
 * every value is a parameter. Which dealers farmers may see is known only by the accounts
 * module, so the caller gives their IDs. That list must never be empty.
 */
@Repository
public class ProductSearchQueries {

	/** What farmers can see: approved, and from one of these dealers. */
	private static final String VISIBLE = " p.status = 'ACTIVE' and p.dealer_id in (:dealerIds)\n";

	/** A filter that is null is not used. */
	private static final String MATCHING = "where" + VISIBLE + """
			  and (cast(:categoryId as integer) is null or p.category_id = :categoryId)
			  and (cast(:cropId as integer) is null
			       or exists (select 1 from product_crop_suitability s
			                  where s.product_id = p.id and s.crop_id = :cropId))
			  and (cast(:minPrice as numeric) is null or p.price_lkr >= :minPrice)
			  and (cast(:maxPrice as numeric) is null or p.price_lkr <= :maxPrice)
			  and (not :inStock or p.stock_status <> 'OUT')
			""";

	private static final String COUNT = "select count(*) from input_products p " + MATCHING;

	private static final String SELECT = """
			select p.id, p.dealer_id, p.name, p.brand, p.description, p.package_size, p.price_lkr, p.stock_status,
			       c.name_en as category_en, c.name_si as category_si, c.name_ta as category_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       (select f.file_id from product_photos f where f.product_id = p.id
			        order by f.sort_order limit 1) as photo_id,
			       exists (select 1 from dealer_shops d where d.dealer_id = p.dealer_id) as has_shop
			from input_products p
			    join product_categories c on c.id = p.category_id
			    join units u on u.id = p.package_unit_id
			""";

	private static final String FIND = SELECT + "where p.id = :id and" + VISIBLE;

	private static final String PHOTOS = """
			select file_id from product_photos where product_id = :id order by sort_order
			""";

	private static final String PAGE = SELECT + MATCHING + """
			order by p.stock_status = 'OUT', p.reviewed_at desc nulls last, p.id desc
			limit :size offset :offset
			""";

	private static final String CROPS_OF = """
			select s.product_id, c.name_en, c.name_si, c.name_ta
			from product_crop_suitability s join crops c on c.id = s.crop_id
			where s.product_id in (:productIds)
			order by c.name_en
			""";

	private static final String CATEGORIES = """
			select c.id, c.name_en, c.name_si, c.name_ta from product_categories c
			where exists (select 1 from input_products p where p.category_id = c.id and""" + VISIBLE + """
			) order by c.id
			""";

	private static final String CROPS = """
			select c.id, c.name_en, c.name_si, c.name_ta from crops c
			where exists (select 1 from product_crop_suitability s join input_products p on p.id = s.product_id
			              where s.crop_id = c.id and""" + VISIBLE + """
			) order by c.name_en
			""";

	private final JdbcClient jdbc;

	ProductSearchQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Everybody with an approved product, also a dealer whom farmers may not see now. */
	public Set<Long> dealersWithProducts() {
		return this.jdbc.sql("select distinct dealer_id from input_products where status = 'ACTIVE'")
			.query(Long.class)
			.set();
	}

	public long count(Collection<Long> dealerIds, ProductFilter filter) {
		return matching(COUNT, dealerIds, filter).query(Long.class).single();
	}

	/** What is out of stock comes last, then the last approved comes first. */
	public List<FoundProduct> findPage(Collection<Long> dealerIds, ProductFilter filter, int size, long offset) {
		return matching(PAGE, dealerIds, filter).param("size", size)
			.param("offset", offset)
			.query((row, number) -> found(row))
			.list();
	}

	/** One product, when farmers can see it (ATC-081). */
	public Optional<FoundProduct> find(Collection<Long> dealerIds, long productId) {
		return this.jdbc.sql(FIND)
			.param("dealerIds", dealerIds)
			.param("id", productId)
			.query((row, number) -> found(row))
			.optional();
	}

	/** The files of all photos, in the order of the dealer. */
	public List<Long> photosOf(long productId) {
		return this.jdbc.sql(PHOTOS).param("id", productId).query(Long.class).list();
	}

	/** The checked crops by product ID. A product without them is left out. */
	public Map<Long, List<TranslatedNames>> cropsOf(Collection<Long> productIds) {
		Map<Long, List<TranslatedNames>> crops = new HashMap<>();
		if (!productIds.isEmpty()) {
			this.jdbc.sql(CROPS_OF).param("productIds", productIds).query((row) -> {
				crops.computeIfAbsent(row.getLong("product_id"), (id) -> new ArrayList<>()).add(names(row, "name"));
			});
		}
		return crops;
	}

	/** The categories that have a product farmers can see. */
	public List<Choice> categories(Collection<Long> dealerIds) {
		return choices(CATEGORIES, dealerIds);
	}

	/** The crops that were checked for a product farmers can see. */
	public List<Choice> crops(Collection<Long> dealerIds) {
		return choices(CROPS, dealerIds);
	}

	private List<Choice> choices(String sql, Collection<Long> dealerIds) {
		return this.jdbc.sql(sql)
			.param("dealerIds", dealerIds)
			.query((row, number) -> new Choice(row.getInt("id"), names(row, "name")))
			.list();
	}

	private StatementSpec matching(String sql, Collection<Long> dealerIds, ProductFilter filter) {
		return this.jdbc.sql(sql)
			.param("dealerIds", dealerIds)
			.param("categoryId", filter.categoryId())
			.param("cropId", filter.cropId())
			.param("minPrice", filter.minPrice())
			.param("maxPrice", filter.maxPrice())
			.param("inStock", filter.inStock());
	}

	private static FoundProduct found(ResultSet row) throws SQLException {
		return new FoundProduct(row.getLong("id"), row.getLong("dealer_id"), names(row, "category"),
				row.getString("name"), row.getString("brand"), row.getString("description"),
				ProductQueries.withoutZeros(row.getBigDecimal("package_size")), names(row, "unit"),
				row.getBigDecimal("price_lkr"), StockStatus.valueOf(row.getString("stock_status")),
				row.getObject("photo_id", Long.class), row.getBoolean("has_shop"));
	}

	private static TranslatedNames names(ResultSet row, String prefix) throws SQLException {
		return new TranslatedNames(row.getString(prefix + "_en"), row.getString(prefix + "_si"),
				row.getString(prefix + "_ta"));
	}

	/** A category or crop to filter by. */
	public record Choice(int id, TranslatedNames names) {

	}

	/**
	 * A product as farmers see it.
	 *
	 * @param brand may be null
	 * @param photoId the file of the first photo, or null
	 * @param hasShop whether the dealer saved a shop that can be opened (ATC-077)
	 */
	public record FoundProduct(long id, long dealerId, TranslatedNames category, String name, String brand,
			String description, BigDecimal packageSize, TranslatedNames packageUnit, BigDecimal priceLkr,
			StockStatus stockStatus, Long photoId, boolean hasShop) {

	}

}
