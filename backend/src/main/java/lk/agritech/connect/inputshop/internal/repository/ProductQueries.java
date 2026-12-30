package lk.agritech.connect.inputshop.internal.repository;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.inputshop.ProductToReview;
import lk.agritech.connect.inputshop.VerifiedCrops;
import lk.agritech.connect.inputshop.internal.domain.ProductStatus;
import lk.agritech.connect.inputshop.internal.domain.StockStatus;
import lk.agritech.connect.inputshop.internal.web.dto.ProductCategoryResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductResponse;
import lk.agritech.connect.inputshop.internal.web.dto.SaveProductRequest;
import lk.agritech.connect.inputshop.internal.web.dto.UpdateStockAndPriceRequest;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * Database work for the products of dealers and their photos (ATC-078), with plain SQL.
 */
@Repository
public class ProductQueries {

	private static final String CATEGORIES = """
			select id, name_en as category_en, name_si as category_si, name_ta as category_ta
			from product_categories order by id
			""";

	private static final String SELECT = """
			select p.id, p.category_id, p.name, p.brand, p.description, p.package_size, p.package_unit_id,
			       p.price_lkr, p.stock_qty, p.stock_status, p.status, p.version, p.dealer_id, p.updated_at,
			       c.name_en as category_en, c.name_si as category_si, c.name_ta as category_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta,
			       array(select f.file_id from product_photos f where f.product_id = p.id
			             order by f.sort_order) as photo_ids
			from input_products p
			    join product_categories c on c.id = p.category_id
			    join units u on u.id = p.package_unit_id
			""";

	private static final String OWN = SELECT + "where p.dealer_id = :dealerId ";

	private static final String LIST = OWN + "order by p.created_at desc, p.id desc";

	private static final String FIND = OWN + "and p.id = :id";

	/** Two changes to one product wait for each other. */
	private static final String FIND_FOR_UPDATE = FIND + " for update of p";

	private static final String INSERT = """
			insert into input_products (dealer_id, category_id, name, brand, description, package_size,
			                            package_unit_id, price_lkr, stock_qty, stock_status)
			values (:dealerId, :categoryId, :name, :brand, :description, :packageSize,
			        :packageUnitId, :priceLkr, :stockQty, :stockStatus)
			returning id
			""";

	/** Waiting for a review again also takes away the earlier decision. */
	private static final String UPDATE = """
			update input_products
			set category_id = :categoryId, name = :name, brand = :brand, description = :description,
			    package_size = :packageSize, package_unit_id = :packageUnitId, price_lkr = :priceLkr,
			    stock_qty = :stockQty, stock_status = :stockStatus, status = :status,
			    reviewed_by = case when :status = 'PENDING_REVIEW' then null else reviewed_by end,
			    reviewed_at = case when :status = 'PENDING_REVIEW' then null else reviewed_at end,
			    version = version + 1, updated_at = now()
			where id = :id
			""";

	/** The checked crops stay: they do not depend on the price or the stock. */
	private static final String UPDATE_STOCK_AND_PRICE = """
			update input_products
			set price_lkr = :priceLkr, stock_qty = :stockQty, stock_status = :stockStatus, status = :status,
			    reviewed_by = case when :status = 'PENDING_REVIEW' then null else reviewed_by end,
			    reviewed_at = case when :status = 'PENDING_REVIEW' then null else reviewed_at end,
			    version = version + 1, updated_at = now()
			where id = :id
			""";

	private static final String WAITING = SELECT + """
			where p.status = 'PENDING_REVIEW' order by p.updated_at, p.id limit :limit offset :offset
			""";

	private static final String LOCK_FOR_REVIEW = """
			select dealer_id, name, status, version from input_products where id = :id for update
			""";

	/** The new version stops a dealer who still has the product open as it was before. */
	private static final String REVIEW = """
			update input_products
			set status = :status, reviewed_by = :adminId, reviewed_at = now(), version = version + 1,
			    updated_at = now()
			where id = :id
			""";

	private static final String ADD_CROP = """
			insert into product_crop_suitability (product_id, crop_id, verified_by, source_note)
			values (:productId, :cropId, :adminId, :source)
			""";

	private static final String PHOTO_USED_BY_ANOTHER = """
			select exists (select 1 from product_photos where file_id in (:fileIds) and product_id <> :productId)
			""";

	private static final String REMOVE_PHOTOS = "delete from product_photos where product_id = :productId";

	private static final String ADD_PHOTO = """
			insert into product_photos (product_id, file_id, sort_order) values (:productId, :fileId, :sortOrder)
			""";

	private final JdbcClient jdbc;

	ProductQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The permitted categories, in their fixed order. */
	public List<ProductCategoryResponse> categories() {
		return this.jdbc.sql(CATEGORIES)
			.query((row, number) -> new ProductCategoryResponse(row.getInt("id"), names(row, "category")))
			.list();
	}

	public boolean categoryExists(int categoryId) {
		return this.jdbc.sql("select exists (select 1 from product_categories where id = :id)")
			.param("id", categoryId)
			.query(Boolean.class)
			.single();
	}

	/** The dealer's products in every status, the newest first. */
	public List<ProductResponse> list(long dealerId) {
		return this.jdbc.sql(LIST).param("dealerId", dealerId).query((row, number) -> product(row)).list();
	}

	/** A product that is surely there, such as one that was just saved. */
	public ProductResponse get(long productId, long dealerId) {
		return find(FIND, productId, dealerId).orElseThrow();
	}

	/** The product, when it is this dealer's. */
	public Optional<ProductResponse> findForUpdate(long productId, long dealerId) {
		return find(FIND_FOR_UPDATE, productId, dealerId);
	}

	/** Saves a product that waits for a review. */
	public long insert(long dealerId, SaveProductRequest product) {
		return withDetails(this.jdbc.sql(INSERT), product).param("dealerId", dealerId).query(Long.class).single();
	}

	public void update(long productId, SaveProductRequest product, ProductStatus status) {
		withDetails(this.jdbc.sql(UPDATE), product).param("id", productId).param("status", status.name()).update();
	}

	/** Changes only the price and the stock (ATC-079). */
	public void updateStockAndPrice(long productId, UpdateStockAndPriceRequest request, ProductStatus status) {
		this.jdbc.sql(UPDATE_STOCK_AND_PRICE)
			.param("id", productId)
			.param("priceLkr", request.priceLkr())
			.param("stockQty", request.stockQty())
			.param("stockStatus", request.stockStatus().name())
			.param("status", status.name())
			.update();
	}

	/** Products of all dealers that wait for a review, the longest waiting first. */
	public List<ProductToReview> findWaiting(int limit, long offset) {
		return this.jdbc.sql(WAITING)
			.param("limit", limit)
			.param("offset", offset)
			.query((row, number) -> toReview(row))
			.list();
	}

	public long countWaiting() {
		return this.jdbc.sql("select count(*) from input_products where status = 'PENDING_REVIEW'")
			.query(Long.class)
			.single();
	}

	/** What a decision needs. The dealer cannot change the product until it is saved. */
	public Optional<ReviewRow> lockForReview(long productId) {
		return this.jdbc.sql(LOCK_FOR_REVIEW)
			.param("id", productId)
			.query((row, number) -> new ReviewRow(row.getLong("dealer_id"), row.getString("name"),
					ProductStatus.valueOf(row.getString("status")), row.getInt("version")))
			.optional();
	}

	/** Saves the decision of an administrator. */
	public void review(long productId, ProductStatus status, long adminId) {
		this.jdbc.sql(REVIEW).param("id", productId).param("status", status.name()).param("adminId", adminId).update();
	}

	/**
	 * Puts these checked crops on the product, in place of the earlier ones (ATC-080).
	 */
	public void replaceCrops(long productId, VerifiedCrops crops, long adminId) {
		removeCrops(productId);
		for (int cropId : crops.cropIds()) {
			this.jdbc.sql(ADD_CROP)
				.param("productId", productId)
				.param("cropId", cropId)
				.param("adminId", adminId)
				.param("source", crops.source())
				.update();
		}
	}

	public void removeCrops(long productId) {
		this.jdbc.sql("delete from product_crop_suitability where product_id = :productId")
			.param("productId", productId)
			.update();
	}

	public boolean photoUsedByAnotherProduct(Collection<Long> fileIds, long productId) {
		return this.jdbc.sql(PHOTO_USED_BY_ANOTHER)
			.param("fileIds", fileIds)
			.param("productId", productId)
			.query(Boolean.class)
			.single();
	}

	/** Puts these photos on the product, in this order, in place of the earlier ones. */
	public void replacePhotos(long productId, List<Long> fileIds) {
		this.jdbc.sql(REMOVE_PHOTOS).param("productId", productId).update();
		for (int order = 0; order < fileIds.size(); order++) {
			this.jdbc.sql(ADD_PHOTO)
				.param("productId", productId)
				.param("fileId", fileIds.get(order))
				.param("sortOrder", order)
				.update();
		}
	}

	private Optional<ProductResponse> find(String sql, long productId, long dealerId) {
		return this.jdbc.sql(sql)
			.param("dealerId", dealerId)
			.param("id", productId)
			.query((row, number) -> product(row))
			.optional();
	}

	private static StatementSpec withDetails(StatementSpec statement, SaveProductRequest product) {
		return statement.param("categoryId", product.categoryId())
			.param("name", product.name())
			.param("brand", product.brand())
			.param("description", product.description())
			.param("packageSize", product.packageSize())
			.param("packageUnitId", product.packageUnitId())
			.param("priceLkr", product.priceLkr())
			.param("stockQty", product.stockQty())
			.param("stockStatus", product.stockStatus().name());
	}

	private static ProductResponse product(ResultSet row) throws SQLException {
		return new ProductResponse(row.getLong("id"), row.getInt("category_id"), names(row, "category"),
				row.getString("name"), row.getString("brand"), row.getString("description"),
				withoutZeros(row.getBigDecimal("package_size")), row.getShort("package_unit_id"), names(row, "unit"),
				row.getBigDecimal("price_lkr"), row.getInt("stock_qty"),
				StockStatus.valueOf(row.getString("stock_status")), ProductStatus.valueOf(row.getString("status")),
				row.getInt("version"), ids(row.getArray("photo_ids")));
	}

	private static ProductToReview toReview(ResultSet row) throws SQLException {
		ProductResponse product = product(row);
		return new ProductToReview(product.id(), product.version(), row.getLong("dealer_id"), product.name(),
				product.brand(), product.description(), product.category(), product.packageSize(),
				product.packageUnit(), product.priceLkr(), product.stockQty(), product.stockStatus().name(),
				row.getTimestamp("updated_at").toInstant(), product.photoIds());
	}

	/** 50 instead of 50.000, and not 5E+1. */
	static BigDecimal withoutZeros(BigDecimal value) {
		BigDecimal stripped = value.stripTrailingZeros();
		return (stripped.scale() < 0) ? stripped.setScale(0) : stripped;
	}

	private static List<Long> ids(Array array) throws SQLException {
		return List.of((Long[]) array.getArray());
	}

	private static TranslatedNames names(ResultSet row, String prefix) throws SQLException {
		return new TranslatedNames(row.getString(prefix + "_en"), row.getString(prefix + "_si"),
				row.getString(prefix + "_ta"));
	}

	/** A product as it is when an administrator decides. */
	public record ReviewRow(long dealerId, String name, ProductStatus status, int version) {

	}

}
