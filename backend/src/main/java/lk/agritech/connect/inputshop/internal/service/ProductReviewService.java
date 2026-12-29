package lk.agritech.connect.inputshop.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.inputshop.ProductReviewApi;
import lk.agritech.connect.inputshop.ProductToReview;
import lk.agritech.connect.inputshop.internal.domain.ProductStatus;
import lk.agritech.connect.inputshop.internal.repository.ProductQueries;
import lk.agritech.connect.inputshop.internal.repository.ProductQueries.ReviewRow;
import lk.agritech.connect.notifications.NewNotification;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.shared.error.ConflictException;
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

	ProductReviewService(ProductQueries products, ProductAuditTrail audit, NotificationsApi notifications) {
		this.products = products;
		this.audit = audit;
		this.notifications = notifications;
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
	public void approve(long productId, int version, long adminId) {
		decide(productId, version, ProductStatus.ACTIVE, adminId, null);
	}

	@Override
	@Transactional
	public void reject(long productId, int version, long adminId, String reason) {
		decide(productId, version, ProductStatus.REJECTED, adminId, reason.strip());
	}

	private void decide(long productId, int version, ProductStatus decision, long adminId, String reason) {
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
		this.products.review(productId, decision, adminId);
		this.audit.reviewed(productId, decision, adminId, reason);
		tellDealer(productId, product, decision, reason);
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
