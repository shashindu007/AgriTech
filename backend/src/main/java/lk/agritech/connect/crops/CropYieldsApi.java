package lk.agritech.connect.crops;

import java.util.Collection;
import java.util.List;

/**
 * What finance may ask about expected and actual harvests (ATC-029). Use it instead of
 * reading the crop_cycles or harvests tables.
 */
public interface CropYieldsApi {

	/**
	 * What was expected and harvested of every crop on these plots, also of finished
	 * crops. This does not check who owns the plots: ask {@code FarmsApi} for the
	 * farmer's plots first.
	 * @return one item for each crop cycle, in no special order
	 */
	List<CropYield> findYieldsOnPlots(Collection<Long> plotIds);

}
