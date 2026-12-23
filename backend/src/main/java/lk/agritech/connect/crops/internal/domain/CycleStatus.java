package lk.agritech.connect.crops.internal.domain;

/**
 * Whether a crop cycle is still going (ER diagram, {@code crop_cycles.status}). A
 * completed or abandoned cycle is history (ATC-017, ATC-025).
 */
public enum CycleStatus {

	ACTIVE, COMPLETED, ABANDONED

}
