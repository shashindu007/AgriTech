package lk.agritech.connect.inputshop.internal.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.CropsApi;
import lk.agritech.connect.inputshop.ProductReviewApi;
import lk.agritech.connect.inputshop.ProductToReview;
import lk.agritech.connect.inputshop.VerifiedCrops;
import lk.agritech.connect.inputshop.internal.domain.ProductStatus;
import lk.agritech.connect.inputshop.internal.repository.ProductQueries;
import lk.agritech.connect.inputshop.internal.repository.ProductQueries.ReviewRow;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators decide which products farmers see (ATC-084). The new status, the audit
 * history and the notification are saved together or not at all.
 */
@Service
class ProductReviewService implements ProductReviewApi {

	static final String OWN_PRODUCT = "This is your own product. Another administrator has to decide it.";

	static final String NOT_WAITING = "This product does not wait for a review any more.";

	static final String CHANGED = "The dealer changed this product in the meantime. Look at it again, then decide.";

	private static final String MY_PRODUCTS = "/my-products";

	private final ProductQueries products;

	private final ProductAuditTrail audit;

	private final NotificationsApi notifications;

	private final CropsApi crops;

	ProductReviewService(ProductQueries products, ProductAuditTrail audit, NotificationsApi notifications,
			CropsApi crops) {
		this.products = products;
		this.audit = audit;
		this.notifications = notifications;
		this.crops = crops;
	}

	@Override
	@Transactional(readOnly = true)
	public List<ProductToReview> findWaiting(int limit, long offset) {
		return this.products.findWaiting(limit, offset);
	}

	@Override
	@Transactional(readOnly = true)
	public long countWaiting() {
		return this.products.countWaiting();
	}

	@Override
	@Transactional
	public void approve(long productId, int version, long adminId, VerifiedCrops crops) {
		ReviewRow product = lockWaiting(productId, version, adminId);
		check(crops);
		this.products.review(productId, ProductStatus.ACTIVE, adminId);
		this.products.replaceCrops(productId, crops, adminId);
		this.audit.approved(productId, adminId, crops);
		tellDealer(productId, product, ProductStatus.ACTIVE, null);
	}

	@Override
	@Transactional
	public void reject(long productId, int version, long adminId, String reason) {
		ReviewRow product = lockWaiting(productId, version, adminId);
		this.products.review(productId, ProductStatus.REJECTED, adminId);
		this.audit.rejected(productId, adminId, reason.strip());
		tellDealer(productId, product, ProductStatus.REJECTED, reason.strip());
	}

	/** The product, when this administrator may decide about it now. */
	private ReviewRow lockWaiting(long productId, int version, long adminId) {
		ReviewRow product = this.products.lockForReview(productId).orElseThrow(() -> new NotFoundException("Product"));
		if (product.dealerId() == adminId) {
			throw new ConflictException(OWN_PRODUCT);
		}
		if (product.status() != ProductStatus.PENDING_REVIEW) {
			throw new ConflictException(NOT_WAITING);
		}
		if (product.version() != version) {
			throw new ConflictException(CHANGED);
		}
		return product;
	}

	private void check(VerifiedCrops crops) {
		if (crops.cropIds().isEmpty()) {
			return;
		}
		List<InvalidField> errors = new ArrayList<>();
		Set<Integer> active = this.crops.listCrops(false).stream().map(CropResponse::id).collect(Collectors.toSet());
		Set<Integer> chosen = Set.copyOf(crops.cropIds());
		if (chosen.size() != crops.cropIds().size() || !active.containsAll(chosen)) {
			errors.add(new InvalidField("cropIds", "Choose each crop once, from the list."));
		}
		if (crops.source() == null) {
			errors.add(new InvalidField("cropSource", "Write where it says that the product suits these crops."));
		}
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	private void tellDealer(long productId, ReviewRow product, ProductStatus decision, String reason) {
		Map<String, String> params = new HashMap<>();
		params.put("result", (decision == ProductStatus.ACTIVE) ? "PRODUCT_APPROVED" : "PRODUCT_REJECTED");
		params.put("product", product.name());
		if (reason != null) {
			params.put("reason", reason);
		}
		// One decision for each version, so a product that comes back is told again
		this.notifications.send(new NewNotification(product.dealerId(), NotificationType.MODERATION, params,
				MY_PRODUCTS, "product:" + productId + ":review:" + product.version()));
	}

}
