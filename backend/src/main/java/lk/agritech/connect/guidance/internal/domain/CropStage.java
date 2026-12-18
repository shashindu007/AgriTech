package lk.agritech.connect.guidance.internal.domain;

/**
 * The crop stage an article is for. The same stages as {@code crop_cycles.current_stage}
 * (ER area 03), so a farmer's current stage can later pick the right guidance.
 */
public enum CropStage {

	LAND_PREP, PLANTING, GROWING, FLOWERING, HARVESTING, COMPLETED

}
