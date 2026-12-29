package lk.agritech.connect.crops;

import java.util.Collection;
import java.util.List;

/**
 * What other modules may ask about the crops that are growing now (ATC-034). Finished
 * crops are never returned.
 */
public interface CropCyclesApi {

	/**
	 * The active crops of <b>all</b> farmers. Only for background jobs: never send this
	 * list to a user.
	 */
	List<ActiveCrop> findAllActive();

	/**
	 * The active crops on these plots. This does not check who owns the plots: ask
	 * {@code FarmsApi} for the farmer's plots first.
	 */
	List<ActiveCrop> findActiveOnPlots(Collection<Long> plotIds);

	/** How many crops all farmers grow now, for the platform statistics (ATC-096). */
	long countActive();

}
