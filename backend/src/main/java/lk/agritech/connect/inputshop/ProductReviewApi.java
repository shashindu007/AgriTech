package lk.agritech.connect.inputshop;

import java.util.List;

/**
 * Reviewing the products of dealers, for the administrator screen (ATC-084). These
 * <strong>do not check who is asking</strong>, so the endpoint that calls them must be
 * for administrators only.
 */
public interface ProductReviewApi {

	/** The products that wait for a review, the longest waiting first. */
	List<ProductToReview> findWaiting(int limit, long offset);

	/** How many products wait in total. */
	long countWaiting();

	/**
	 * Lets farmers see a product, and tells its dealer.
	 * @param version the version the administrator saw
	 * @param crops the crops the administrator checked for this product (ATC-080)
	 * @throws lk.agritech.connect.shared.error.InvalidInputException when a crop is not
	 * in the list of active crops, or the source is missing (400, field {@code cropIds}
	 * or {@code cropSource})
	 * @throws lk.agritech.connect.shared.error.NotFoundException when there is no such
	 * product (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException when it does not wait
	 * any more, was changed in the meantime, or is the administrator's own (409)
	 */
	void approve(long productId, int version, long adminId, VerifiedCrops crops);

	/**
	 * Refuses a product. Its dealer reads the reason, and can correct the product to ask
	 * again.
	 * @param version the version the administrator saw
	 * @param reason 1 to 500 characters
	 * @throws lk.agritech.connect.shared.error.NotFoundException as for approving (404)
	 * @throws lk.agritech.connect.shared.error.ConflictException as for approving (409)
	 */
	void reject(long productId, int version, long adminId, String reason);

}
