package lk.agritech.connect.inputshop.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.inputshop.internal.repository.ProductQueries;
import lk.agritech.connect.inputshop.internal.web.dto.ProductCategoryResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductResponse;
import lk.agritech.connect.inputshop.internal.web.dto.SaveProductRequest;
import lk.agritech.connect.inputshop.internal.web.dto.UpdateStockAndPriceRequest;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.UnitResponse;
import lk.agritech.connect.shared.masterdata.UnitRules;
import lk.agritech.connect.shared.storage.FilePurpose;
import lk.agritech.connect.shared.storage.FileService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The products a dealer sells (ATC-078). A new product waits for an administrator
 * (ATC-084), and so does an approved one after its details change.
 */
@Service
public class ProductService {

	private static final String PHOTOS = "photoIds";

	private static final String PACKAGE_UNIT = "packageUnitId";

	/** Nothing is sold in packages of an area. */
	private static final String AREA_KIND = "AREA";

	private static final InvalidField STOCK_DOES_NOT_FIT = new InvalidField("stockQty",
			"Enter 0 only for a product that is out of stock.");

	private final ProductQueries products;

	private final AccountsApi accounts;

	private final MasterDataService masterData;

	private final FileService files;

	ProductService(ProductQueries products, AccountsApi accounts, MasterDataService masterData, FileService files) {
		this.products = products;
		this.accounts = accounts;
		this.masterData = masterData;
		this.files = files;
	}

	/** The permitted categories. */
	@Transactional(readOnly = true)
	public List<ProductCategoryResponse> categories() {
		return this.products.categories();
	}

	/** The dealer's own products in every status, the newest first. */
	@Transactional(readOnly = true)
	public List<ProductResponse> listMine(long dealerId) {
		return this.products.list(dealerId);
	}

	/**
	 * Saves a new product that waits for a review.
	 * @throws ApiException when the dealer is not verified now (403)
	 * @throws InvalidInputException when a value does not fit (400)
	 */
	@Transactional
	public ProductResponse create(long dealerId, SaveProductRequest request) {
		checkVerified(dealerId);
		check(request, null);
		long productId = this.products.insert(dealerId, request);
		savePhotos(productId, dealerId, request.photos());
		return this.products.get(productId, dealerId);
	}

	/**
	 * Changes a product. An approved one waits for a review again, unless only its price
	 * or stock is new.
	 * @throws ApiException when the dealer is not verified now (403)
	 * @throws NotFoundException when the product is not this dealer's (404)
	 * @throws InvalidInputException when a value does not fit (400)
	 * @throws ConflictException when it was changed in the meantime (409)
	 */
	@Transactional
	public ProductResponse update(long productId, long dealerId, SaveProductRequest request) {
		checkVerified(dealerId);
		if (request.version() == null) {
			throw invalid("version", "Send the version of the product.");
		}
		ProductResponse now = lock(productId, dealerId, request.version());
		check(request, now);
		boolean changed = detailsChanged(now, request);
		this.products.update(productId, request, now.status().afterChange(changed));
		if (changed) {
			// The administrator checked the crops for the product as it was (ATC-080)
			this.products.removeCrops(productId);
		}
		savePhotos(productId, dealerId, request.photos());
		return this.products.get(productId, dealerId);
	}

	/**
	 * Changes only the price and the stock (ATC-079), so an approved product stays
	 * approved. Orders that were placed keep their price: it was copied into the order.
	 * @throws ApiException when the dealer is not verified now (403)
	 * @throws NotFoundException when the product is not this dealer's (404)
	 * @throws InvalidInputException when the number does not fit the stock status (400)
	 * @throws ConflictException when it was changed in the meantime (409)
	 */
	@Transactional
	public ProductResponse updateStockAndPrice(long productId, long dealerId, UpdateStockAndPriceRequest request) {
		checkVerified(dealerId);
		ProductResponse now = lock(productId, dealerId, request.version());
		if (!request.stockStatus().fits(request.stockQty())) {
			throw new InvalidInputException(List.of(STOCK_DOES_NOT_FIT));
		}
		this.products.updateStockAndPrice(productId, request, now.status().afterChange(false));
		return this.products.get(productId, dealerId);
	}

	/**
	 * The product as the dealer saw it. Nobody else can change it until this is saved.
	 */
	private ProductResponse lock(long productId, long dealerId, int seenVersion) {
		ProductResponse now = this.products.findForUpdate(productId, dealerId)
			.orElseThrow(() -> new NotFoundException("Product"));
		if (now.version() != seenVersion) {
			throw new ConflictException("This product was changed in the meantime. Look at it again, then try again.");
		}
		return now;
	}

	/** The role stays in a token for some minutes after the approval is taken back. */
	private void checkVerified(long dealerId) {
		if (!this.accounts.findVerified(Set.of(dealerId), "DEALER").contains(dealerId)) {
			throw new ApiException(ErrorCode.FORBIDDEN, "Only verified dealers can list products.");
		}
	}

	private void check(SaveProductRequest request, ProductResponse now) {
		List<InvalidField> errors = new ArrayList<>();
		if (!this.products.categoryExists(request.categoryId())) {
			errors
				.add(new InvalidField("categoryId", "Products of this kind are not permitted. Choose from the list."));
		}
		Optional<UnitResponse> unit = findUnit(request.packageUnitId(), now);
		if (unit.isEmpty()) {
			errors.add(new InvalidField(PACKAGE_UNIT, "Choose a unit of weight, volume or pieces."));
		}
		else if (!UnitRules.quantityFits(request.packageSize(), unit.get().kind())) {
			errors.add(new InvalidField("packageSize", "Enter a whole number of pieces."));
		}
		if (!request.stockStatus().fits(request.stockQty())) {
			errors.add(STOCK_DOES_NOT_FIT);
		}
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	/** An inactive unit is only for a product that has it already. */
	private Optional<UnitResponse> findUnit(short unitId, ProductResponse now) {
		boolean kept = now != null && now.packageUnitId() == unitId;
		return this.masterData.listUnits(kept)
			.stream()
			.filter((unit) -> unit.id() == unitId && !AREA_KIND.equals(unit.kind()))
			.findFirst();
	}

	private static boolean detailsChanged(ProductResponse now, SaveProductRequest request) {
		return now.categoryId() != request.categoryId() || !now.name().equals(request.name())
				|| !Objects.equals(now.brand(), request.brand()) || !now.description().equals(request.description())
				|| now.packageSize().compareTo(request.packageSize()) != 0
				|| now.packageUnitId() != request.packageUnitId() || !now.photoIds().equals(request.photos());
	}

	/**
	 * Only the dealer's own photos, uploaded for a product and not on another product. An
	 * error takes back the whole change.
	 */
	private void savePhotos(long productId, long dealerId, List<Long> photoIds) {
		if (Set.copyOf(photoIds).size() != photoIds.size()) {
			throw invalid(PHOTOS, "Add each photo only once.");
		}
		this.files.checkOwned(photoIds, dealerId, FilePurpose.PRODUCT_PHOTO, PHOTOS);
		if (!photoIds.isEmpty() && this.products.photoUsedByAnotherProduct(photoIds, productId)) {
			throw invalid(PHOTOS, "A photo is on another product. Upload it again.");
		}
		this.products.replacePhotos(productId, photoIds);
	}

	private static InvalidInputException invalid(String field, String message) {
		return new InvalidInputException(List.of(new InvalidField(field, message)));
	}

}
