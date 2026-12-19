package lk.agritech.connect.crops;

import java.util.List;

import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * What other modules may ask the crops module about the crop list (ATC-098).
 * <p>
 * Crops and varieties are never deleted: a deactivated one is left out of new forms, but
 * old records (crop cycles, prices, listings) still show it. Permissions are checked by
 * the calling controller.
 */
public interface CropsApi {

	/**
	 * Crops by English name.
	 * @param includeInactive {@code true} for the admin list, {@code false} for forms
	 */
	List<CropResponse> listCrops(boolean includeInactive);

	/**
	 * One crop, also when it is deactivated (old records need its name).
	 * @throws NotFoundException when the crop does not exist
	 */
	CropResponse findCrop(int cropId);

	/**
	 * Varieties of one crop by name.
	 * @param includeInactive {@code true} for the admin list, {@code false} for forms
	 * @throws NotFoundException when the crop does not exist
	 */
	List<VarietyResponse> listVarieties(int cropId, boolean includeInactive);

	/**
	 * Adds a crop. It is active.
	 * @throws ConflictException when a crop with the same English name exists
	 */
	CropResponse createCrop(CropDetails details);

	/**
	 * Changes a crop's names, category and default unit.
	 * @throws NotFoundException when the crop does not exist
	 * @throws ConflictException when another crop has the same English name
	 */
	CropResponse updateCrop(int cropId, CropDetails details);

	/**
	 * Activates or deactivates a crop.
	 * @throws NotFoundException when the crop does not exist
	 */
	CropResponse setCropActive(int cropId, boolean active);

	/**
	 * Adds a variety to a crop. It is active.
	 * @throws NotFoundException when the crop does not exist
	 * @throws ConflictException when the crop already has a variety with this English
	 * name
	 */
	VarietyResponse createVariety(int cropId, TranslatedNames names);

	/**
	 * Changes a variety's names.
	 * @throws NotFoundException when the variety does not exist
	 * @throws ConflictException when the crop already has another variety with this name
	 */
	VarietyResponse updateVariety(int varietyId, TranslatedNames names);

	/**
	 * Activates or deactivates a variety.
	 * @throws NotFoundException when the variety does not exist
	 */
	VarietyResponse setVarietyActive(int varietyId, boolean active);

}
