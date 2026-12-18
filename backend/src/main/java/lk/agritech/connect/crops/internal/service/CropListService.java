package lk.agritech.connect.crops.internal.service;

import java.util.List;

import lk.agritech.connect.crops.CropDetails;
import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.CropsApi;
import lk.agritech.connect.crops.VarietyResponse;
import lk.agritech.connect.crops.internal.repository.CropQueries;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The crop list (ATC-098): crops and their varieties, with names in three languages.
 * Nothing is ever deleted; deactivating hides an item from new forms only.
 * <p>
 * Names are unique without caring about case. The service checks first, for a clear
 * message; the database indexes catch two saves at the same moment, and that also becomes
 * a 409.
 */
@Service
@Transactional(readOnly = true)
class CropListService implements CropsApi {

	static final String CROP_NAME_TAKEN = "A crop with this English name already exists.";

	static final String VARIETY_NAME_TAKEN = "This crop already has a variety with this name.";

	static final String UNIT_NOT_USABLE = "Choose a unit from the list.";

	private final CropQueries queries;

	private final MasterDataService masterData;

	CropListService(CropQueries queries, MasterDataService masterData) {
		this.queries = queries;
		this.masterData = masterData;
	}

	@Override
	public List<CropResponse> listCrops(boolean includeInactive) {
		return this.queries.findCrops(includeInactive);
	}

	@Override
	public CropResponse findCrop(int cropId) {
		return this.queries.findCrop(cropId).orElseThrow(() -> new NotFoundException("Crop"));
	}

	@Override
	public List<VarietyResponse> listVarieties(int cropId, boolean includeInactive) {
		findCrop(cropId);
		return this.queries.findVarieties(cropId, includeInactive);
	}

	@Override
	@Transactional
	public CropResponse createCrop(CropDetails details) {
		checkUnit(details);
		if (this.queries.cropNameTaken(details.names().nameEn(), null)) {
			throw new ConflictException(CROP_NAME_TAKEN);
		}
		try {
			return findCrop(this.queries.insertCrop(details));
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException(CROP_NAME_TAKEN);
		}
	}

	@Override
	@Transactional
	public CropResponse updateCrop(int cropId, CropDetails details) {
		findCrop(cropId);
		checkUnit(details);
		if (this.queries.cropNameTaken(details.names().nameEn(), cropId)) {
			throw new ConflictException(CROP_NAME_TAKEN);
		}
		try {
			this.queries.updateCrop(cropId, details);
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException(CROP_NAME_TAKEN);
		}
		return findCrop(cropId);
	}

	@Override
	@Transactional
	public CropResponse setCropActive(int cropId, boolean active) {
		if (this.queries.setCropActive(cropId, active) == 0) {
			throw new NotFoundException("Crop");
		}
		return findCrop(cropId);
	}

	@Override
	@Transactional
	public VarietyResponse createVariety(int cropId, TranslatedNames names) {
		findCrop(cropId);
		if (this.queries.varietyNameTaken(cropId, names.nameEn(), null)) {
			throw new ConflictException(VARIETY_NAME_TAKEN);
		}
		try {
			return findVariety(this.queries.insertVariety(cropId, names));
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException(VARIETY_NAME_TAKEN);
		}
	}

	@Override
	@Transactional
	public VarietyResponse updateVariety(int varietyId, TranslatedNames names) {
		VarietyResponse variety = findVariety(varietyId);
		if (this.queries.varietyNameTaken(variety.cropId(), names.nameEn(), varietyId)) {
			throw new ConflictException(VARIETY_NAME_TAKEN);
		}
		try {
			this.queries.updateVariety(varietyId, names);
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException(VARIETY_NAME_TAKEN);
		}
		return findVariety(varietyId);
	}

	@Override
	@Transactional
	public VarietyResponse setVarietyActive(int varietyId, boolean active) {
		if (this.queries.setVarietyActive(varietyId, active) == 0) {
			throw new NotFoundException("Variety");
		}
		return findVariety(varietyId);
	}

	private VarietyResponse findVariety(int varietyId) {
		return this.queries.findVariety(varietyId).orElseThrow(() -> new NotFoundException("Variety"));
	}

	/**
	 * A new or changed crop may only use a unit that exists and is active.
	 */
	private void checkUnit(CropDetails details) {
		Short unitId = details.defaultUnitId();
		if (unitId != null && !this.masterData.isActiveUnit(unitId)) {
			throw new ApiException(ErrorCode.BAD_REQUEST, UNIT_NOT_USABLE);
		}
	}

}
