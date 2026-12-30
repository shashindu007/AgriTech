package lk.agritech.connect.inputshop.internal.domain;

/** Where a product is on its way to the farmers (ATC-078, ATC-084). */
public enum ProductStatus {

	/** An administrator has to look at it first. */
	PENDING_REVIEW,

	/** Approved: the only status that farmers may see. */
	ACTIVE,

	REJECTED,

	/** Taken away by an administrator. */
	HIDDEN;

	/**
	 * The status after the dealer changes the product.
	 * @param detailsChanged whether something other than the price and the stock is new
	 */
	public ProductStatus afterChange(boolean detailsChanged) {
		return switch (this) {
			// What an administrator approved is not what farmers would see now
			case ACTIVE -> detailsChanged ? PENDING_REVIEW : ACTIVE;
			// The price can be the reason for the refusal, so any change asks again
			case REJECTED, PENDING_REVIEW -> PENDING_REVIEW;
			// A change by the dealer must not bring it back
			case HIDDEN -> HIDDEN;
		};
	}

}
