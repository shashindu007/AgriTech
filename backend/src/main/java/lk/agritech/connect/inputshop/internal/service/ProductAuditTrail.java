package lk.agritech.connect.inputshop.internal.service;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.inputshop.VerifiedCrops;
import lk.agritech.connect.inputshop.internal.domain.ProductStatus;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * Records decisions about products for the audit history (ATC-084). Orders are recorded
 * by {@link InputOrderAuditListener}.
 */
@Component
class ProductAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	static final String PRODUCT_APPROVED = "PRODUCT_APPROVED";

	static final String PRODUCT_REJECTED = "PRODUCT_REJECTED";

	private final AuditLog audit;

	ProductAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	/** Records an approval, with the crops that were checked (ATC-080). */
	void approved(long productId, long adminId, VerifiedCrops crops) {
		Map<String, Object> after = new HashMap<>();
		after.put("status", ProductStatus.ACTIVE);
		if (!crops.cropIds().isEmpty()) {
			after.put("cropIds", crops.cropIds());
			after.put("cropSource", crops.source());
		}
		record(PRODUCT_APPROVED, productId, adminId, null, after);
	}

	void rejected(long productId, long adminId, String reason) {
		record(PRODUCT_REJECTED, productId, adminId, reason, Map.of("status", ProductStatus.REJECTED));
	}

	private void record(String action, long productId, long adminId, String reason, Map<String, ?> after) {
		this.audit.record(new AuditEntry(adminId, action, "input_products", productId, reason,
				Map.of("status", ProductStatus.PENDING_REVIEW), after));
	}

}
