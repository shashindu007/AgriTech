package lk.agritech.connect.crops;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

/**
 * What the marketplace may ask about a farmer's produce (ATC-054). Use it instead of
 * reading the harvests or crop_cycles tables.
 * <p>
 * Every method answers only for the given owner, so produce of another farmer is "not
 * found" (404), never "forbidden". Only {@link #release} and {@link #findCropCycleId}
 * have no owner to check.
 */
public interface HarvestsApi {

	/** The owner's harvests with something left to list, the latest first. */
	List<HarvestStock> findStock(long ownerId);

	/** The owner's active crops, which can be listed as planned produce. */
	List<GrowingCrop> findGrowingCrops(long ownerId);

	/**
	 * @return the crop when it is this owner's and still active
	 */
	Optional<GrowingCrop> findGrowingCrop(long cropCycleId, long ownerId);

	/**
	 * Keeps a part of a harvest for a listing, so it cannot be listed again. Call it in
	 * the transaction that saves the listing: when that fails, nothing is kept.
	 * @param quantity above 0, in the unit of the harvest
	 * @return the harvest, with what is left after this
	 * @throws InvalidInputException when pieces are not a whole number
	 * @throws NotFoundException when the harvest is not this owner's
	 * @throws ConflictException when less than this quantity is left
	 */
	HarvestStock commit(long harvestId, long ownerId, BigDecimal quantity);

	/**
	 * Gives back a part that was kept with {@link #commit}, so it can be listed again
	 * (ATC-056). The caller has checked that the listing is the farmer's own. The owner
	 * is not asked again, because it must also work after the farmer has removed the
	 * plot. Call it in the transaction that changes the listing.
	 * @param quantity above 0, and not more than was kept
	 */
	void release(long harvestId, BigDecimal quantity);

	/**
	 * The crop cycle a harvest came from (ATC-072), also when the crop is finished or the
	 * farmer has removed the plot. This does not check the owner: the caller knows that
	 * the harvest is the farmer's own.
	 * @return the crop cycle ID, or empty when there is no such harvest
	 */
	Optional<Long> findCropCycleId(long harvestId);

}
