package lk.agritech.connect.crops.internal.domain;

/**
 * Where a crop is in its life (ER diagram, {@code crop_cycles.current_stage} and
 * {@code crop_stage_changes.stage}).
 */
public enum CropStage {

	LAND_PREP, PLANTING, GROWING, FLOWERING, HARVESTING, COMPLETED

}
