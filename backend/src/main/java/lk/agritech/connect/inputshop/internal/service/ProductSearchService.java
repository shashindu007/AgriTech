package lk.agritech.connect.inputshop.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.ApprovedDealer;
import lk.agritech.connect.inputshop.internal.domain.ProductFilter;
import lk.agritech.connect.inputshop.internal.repository.ProductSearchQueries;
import lk.agritech.connect.inputshop.internal.repository.ProductSearchQueries.Choice;
import lk.agritech.connect.inputshop.internal.repository.ProductSearchQueries.FoundProduct;
import lk.agritech.connect.inputshop.internal.web.dto.FoundProductResponse;
import lk.agritech.connect.inputshop.internal.web.dto.FoundProductResponse.ProductDealer;
import lk.agritech.connect.inputshop.internal.web.dto.ProductDetailsResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductFilterOptionsResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductFilterOptionsResponse.ProductChoice;
import lk.agritech.connect.inputshop.internal.web.dto.ProductSearchResponse;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.DistrictResponse;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import lk.agritech.connect.shared.storage.FileLink;
import lk.agritech.connect.shared.storage.FileService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Farmers find supplies (ATC-080): only approved products of dealers who are verified and
 * not suspended now. The accounts module is asked every time, so a product disappears as
 * soon as its dealer loses the approval.
 */
@Service
public class ProductSearchService {

	private final ProductSearchQueries products;

	private final AccountsApi accounts;

	private final MasterDataService lists;

	private final FileService files;

	private final DealerShopService shops;

	ProductSearchService(ProductSearchQueries products, AccountsApi accounts, MasterDataService lists,
			FileService files, DealerShopService shops) {
		this.products = products;
		this.accounts = accounts;
		this.lists = lists;
		this.files = files;
		this.shops = shops;
	}

	/** One page of the products that match every filter. */
	@Transactional(readOnly = true)
	public ProductSearchResponse search(ProductFilter filter, int page, int size) {
		Map<Long, ApprovedDealer> dealers = new HashMap<>(visibleDealers());
		if (filter.districtId() != null) {
			dealers.values().removeIf((dealer) -> dealer.districtId() != filter.districtId());
		}
		if (dealers.isEmpty()) {
			return new ProductSearchResponse(List.of(), page, size, 0, 0);
		}
		long totalItems = this.products.count(dealers.keySet(), filter);
		List<FoundProduct> found = this.products.findPage(dealers.keySet(), filter, size, (long) page * size);
		return new ProductSearchResponse(toResponses(found, dealers), page, size, totalItems,
				(int) ((totalItems + size - 1) / size));
	}

	/**
	 * One product with all its photos and the shop of its dealer (ATC-081).
	 * @throws NotFoundException when farmers cannot see it, also when it is not approved
	 * (404)
	 */
	@Transactional(readOnly = true)
	public ProductDetailsResponse find(long productId) {
		Map<Long, ApprovedDealer> dealers = visibleDealers();
		FoundProduct product = findVisible(productId, dealers);
		List<Long> photoIds = this.products.photosOf(productId);
		Map<Long, FileLink> links = this.files.links(photoIds);
		List<String> photoUrls = photoIds.stream().map(links::get).filter(Objects::nonNull).map(FileLink::url).toList();
		return new ProductDetailsResponse(toResponses(List.of(product), dealers).get(0), photoUrls,
				product.hasShop() ? this.shops.find(product.dealerId()).shop() : null);
	}

	/**
	 * A product that a farmer wants to order (ATC-082), with the same rule for what
	 * farmers can see.
	 * @throws NotFoundException when farmers cannot see it (404)
	 */
	FoundProduct findVisible(long productId) {
		return findVisible(productId, visibleDealers());
	}

	private FoundProduct findVisible(long productId, Map<Long, ApprovedDealer> dealers) {
		if (dealers.isEmpty()) {
			throw notFound();
		}
		return this.products.find(dealers.keySet(), productId).orElseThrow(ProductSearchService::notFound);
	}

	/** What the filters can offer now. */
	@Transactional(readOnly = true)
	public ProductFilterOptionsResponse filterOptions() {
		Map<Long, ApprovedDealer> dealers = visibleDealers();
		if (dealers.isEmpty()) {
			return new ProductFilterOptionsResponse(List.of(), List.of(), List.of());
		}
		Set<Short> districtIds = dealers.values().stream().map(ApprovedDealer::districtId).collect(Collectors.toSet());
		// A deactivated district too: a dealer may still be there
		List<ProductChoice> districts = this.lists.listDistricts(true)
			.stream()
			.filter((district) -> districtIds.contains(district.id()))
			.map(ProductSearchService::toChoice)
			.toList();
		return new ProductFilterOptionsResponse(toChoices(this.products.categories(dealers.keySet())),
				toChoices(this.products.crops(dealers.keySet())), districts);
	}

	/** The dealers with an approved product whom farmers may see, by user ID. */
	private Map<Long, ApprovedDealer> visibleDealers() {
		return this.accounts.findApprovedDealers(this.products.dealersWithProducts());
	}

	/**
	 * Call it only with products farmers can see: that is the check before a link to a
	 * photo is made.
	 */
	private List<FoundProductResponse> toResponses(List<FoundProduct> found, Map<Long, ApprovedDealer> dealers) {
		Map<Long, List<TranslatedNames>> crops = this.products.cropsOf(found.stream().map(FoundProduct::id).toList());
		Map<Long, FileLink> photos = this.files
			.links(found.stream().map(FoundProduct::photoId).filter(Objects::nonNull).toList());
		Map<Short, TranslatedNames> districts = new HashMap<>();
		return found.stream().map((product) -> {
			ApprovedDealer dealer = dealers.get(product.dealerId());
			FileLink photo = (product.photoId() != null) ? photos.get(product.photoId()) : null;
			return new FoundProductResponse(product.id(), product.category(), product.name(), product.brand(),
					product.description(), product.packageSize(), product.packageUnit(), product.priceLkr(),
					product.stockStatus(), crops.getOrDefault(product.id(), List.of()),
					(photo != null) ? photo.url() : null,
					new ProductDealer(product.dealerId(), dealer.businessName(),
							districts.computeIfAbsent(dealer.districtId(), this.lists::districtNames),
							product.hasShop()));
		}).toList();
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Product");
	}

	private static List<ProductChoice> toChoices(List<Choice> rows) {
		return rows.stream()
			.map((row) -> new ProductChoice(row.id(), row.names().nameEn(), row.names().nameSi(), row.names().nameTa()))
			.toList();
	}

	private static ProductChoice toChoice(DistrictResponse district) {
		return new ProductChoice(district.id(), district.nameEn(), district.nameSi(), district.nameTa());
	}

}
