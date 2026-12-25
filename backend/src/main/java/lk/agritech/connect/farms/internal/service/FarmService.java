package lk.agritech.connect.farms.internal.service;

import java.util.List;

import lk.agritech.connect.farms.internal.repository.FarmFormQueries;
import lk.agritech.connect.farms.internal.repository.FarmQueries;
import lk.agritech.connect.farms.internal.web.dto.FarmFormOptionsResponse;
import lk.agritech.connect.farms.internal.web.dto.FarmResponse;
import lk.agritech.connect.farms.internal.web.dto.SaveFarmRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's farms (ATC-010). Every method works only on the farms of the given owner: a
 * farm of someone else is "not found" (404), so its ID tells nothing.
 */
@Service
public class FarmService {

	private final FarmQueries farms;

	private final FarmFormQueries formLists;

	FarmService(FarmQueries farms, FarmFormQueries formLists) {
		this.farms = farms;
		this.formLists = formLists;
	}

	@Transactional(readOnly = true)
	public List<FarmResponse> list(long ownerId) {
		return this.farms.list(ownerId).stream().map(FarmService::toResponse).toList();
	}

	/**
	 * @throws NotFoundException when the farm is not this owner's
	 */
	@Transactional(readOnly = true)
	public FarmResponse get(long farmId, long ownerId) {
		return this.farms.find(farmId, ownerId).map(FarmService::toResponse).orElseThrow(FarmService::notFound);
	}

	/**
	 * @throws InvalidInputException when the district does not exist (400)
	 * @throws ConflictException when the owner already has a farm with this name (409)
	 */
	@Transactional
	public FarmResponse create(long ownerId, SaveFarmRequest request) {
		checkDistrict(request.districtId());
		long farmId = this.farms.insert(ownerId, request.name(), request.districtId(), request.village())
			.orElseThrow(() -> nameTaken(request.name()));
		return get(farmId, ownerId);
	}

	/**
	 * @throws NotFoundException when the farm is not this owner's (404)
	 * @throws InvalidInputException when the district does not exist (400)
	 * @throws ConflictException when another farm of the owner has the new name (409)
	 */
	@Transactional
	public FarmResponse update(long farmId, long ownerId, SaveFarmRequest request) {
		FarmResponse current = get(farmId, ownerId);
		// A farm may keep a district that was deactivated later; a new choice must be
		// active
		if (current.districtId() != request.districtId()) {
			checkDistrict(request.districtId());
		}
		boolean changed;
		try {
			changed = this.farms.update(farmId, ownerId, request.name(), request.districtId(), request.village());
		}
		catch (DuplicateKeyException ex) {
			throw nameTaken(request.name());
		}
		if (!changed) {
			throw notFound();
		}
		return get(farmId, ownerId);
	}

	/** Districts and land area units for the farm and plot forms. */
	@Transactional(readOnly = true)
	public FarmFormOptionsResponse formOptions() {
		return new FarmFormOptionsResponse(
				this.formLists.districts()
					.stream()
					.map((d) -> new FarmFormOptionsResponse.District(d.id(), d.nameEn(), d.nameSi(), d.nameTa(),
							d.active()))
					.toList(),
				this.formLists.areaUnits()
					.stream()
					.map((u) -> new FarmFormOptionsResponse.AreaUnit(u.code(), u.nameEn(), u.nameSi(), u.nameTa(),
							u.toSquareMetres(), u.active()))
					.toList());
	}

	private void checkDistrict(short districtId) {
		if (!this.farms.districtExists(districtId)) {
			throw new InvalidInputException(
					List.of(new InvalidField("districtId", "Choose a district from the list.")));
		}
	}

	private static FarmResponse toResponse(FarmQueries.FarmRow row) {
		return new FarmResponse(row.id(), row.name(), row.districtId(), row.village(), row.plotCount());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Farm");
	}

	private static ConflictException nameTaken(String name) {
		return new ConflictException("You already have a farm called '" + name + "'. Use another name.");
	}

}
