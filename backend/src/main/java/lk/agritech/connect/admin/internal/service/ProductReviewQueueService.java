package lk.agritech.connect.admin.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.ApprovedDealer;
import lk.agritech.connect.admin.internal.web.dto.ProductReviewItemResponse;
import lk.agritech.connect.admin.internal.web.dto.ProductReviewPageResponse;
import lk.agritech.connect.inputshop.ProductReviewApi;
import lk.agritech.connect.inputshop.ProductToReview;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The waiting products with the names of their dealers (ATC-084). The inputshop module
 * keeps the products and decides about them.
 */
@Service
public class ProductReviewQueueService {

	/** Products on one page. Each can have photos, so it is a short page. */
	public static final int PAGE_SIZE = 10;

	private final ProductReviewApi products;

	private final AccountsApi accounts;

	ProductReviewQueueService(ProductReviewApi products, AccountsApi accounts) {
		this.products = products;
		this.accounts = accounts;
	}

	/**
	 * The longest waiting come first.
	 * @param page from 0
	 */
	@Transactional(readOnly = true)
	public ProductReviewPageResponse find(int page, long adminId) {
		long total = this.products.countWaiting();
		List<ProductToReview> waiting = this.products.findWaiting(PAGE_SIZE, (long) page * PAGE_SIZE);
		Set<Long> dealers = waiting.stream().map(ProductToReview::dealerId).collect(Collectors.toSet());
		Map<Long, String> names = this.accounts.findNames(dealers);
		Map<Long, String> businesses = businessNames(dealers);
		List<ProductReviewItemResponse> items = waiting.stream()
			.map((product) -> new ProductReviewItemResponse(product, names.get(product.dealerId()),
					businesses.get(product.dealerId()), product.dealerId() == adminId))
			.toList();
		return new ProductReviewPageResponse(items, page, PAGE_SIZE, total,
				(int) ((total + PAGE_SIZE - 1) / PAGE_SIZE));
	}

	private Map<Long, String> businessNames(Set<Long> dealers) {
		Map<Long, String> names = new HashMap<>();
		for (long dealer : dealers) {
			this.accounts.findApprovedDealer(dealer)
				.map(ApprovedDealer::businessName)
				.ifPresent((name) -> names.put(dealer, name));
		}
		return names;
	}

}
