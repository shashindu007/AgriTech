package lk.agritech.connect.inputshop.internal.service;

import java.util.Map;

import lk.agritech.connect.inputshop.internal.domain.ProductStatus;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the inputshop module records changes for the audit history
 * (ATC-084).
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

	/**
	 * Records a decision of an administrator.
	 * @param reason null for an approval
	 */
	void reviewed(long productId, ProductStatus decision, long adminId, String reason) {
		String action = (decision == ProductStatus.ACTIVE) ? PRODUCT_APPROVED : PRODUCT_REJECTED;
		this.audit.record(new AuditEntry(adminId, action, "input_products", productId, reason,
				Map.of("status", ProductStatus.PENDING_REVIEW), Map.of("status", decision)));
	}

}
