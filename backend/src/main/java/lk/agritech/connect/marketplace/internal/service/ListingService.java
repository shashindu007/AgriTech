package lk.agritech.connect.marketplace.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.crops.GrowingCrop;
import lk.agritech.connect.crops.HarvestStock;
import lk.agritech.connect.crops.HarvestsApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.ListingRow;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.NewListing;
import lk.agritech.connect.marketplace.internal.web.dto.CreateListingRequest;
import lk.agritech.connect.marketplace.internal.web.dto.ListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSourcesResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.UnitResponse;
import lk.agritech.connect.shared.masterdata.UnitRules;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's produce listings (ATC-054). A listing comes from a recorded harvest, or is
 * marked as planned. The crops module checks that the harvest or crop is the farmer's
 * own.
 */
@Service
public class ListingService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	/** The same kinds of unit a harvest can have. */
	private static final Set<String> PRODUCE_KINDS = Set.of("WEIGHT", "COUNT");

	private final ListingQueries listings;

	private final HarvestsApi harvests;

	private final FarmsApi farms;

	private final MasterDataService masterData;

	ListingService(ListingQueries listings, HarvestsApi harvests, FarmsApi farms, MasterDataService masterData) {
		this.listings = listings;
		this.harvests = harvests;
		this.farms = farms;
		this.masterData = masterData;
	}

	/** The farmer's own listings in every status, the newest first. */
	@Transactional(readOnly = true)
	public List<ListingResponse> listMine(long farmerId) {
		return this.listings.list(farmerId).stream().map(ListingService::toResponse).toList();
	}

	/** What the farmer can make a listing from. */
	@Transactional(readOnly = true)
	public ListingSourcesResponse sources(long farmerId) {
		return new ListingSourcesResponse(this.harvests.findStock(farmerId), this.harvests.findGrowingCrops(farmerId));
	}

	/**
	 * Saves a draft listing. One transaction: the quantity of a harvest is kept for the
	 * listing only when the listing is saved.
	 * @throws InvalidInputException when a value is missing or does not fit (400)
	 * @throws NotFoundException when the harvest or active crop is not this farmer's
	 * (404)
	 * @throws ConflictException when less than this quantity of the harvest is left (409)
	 */
	@Transactional
	public ListingResponse create(long farmerId, CreateListingRequest request) {
		NewListing listing = (request.listingKind() == ListingKind.HARVESTED) ? fromHarvest(farmerId, request)
				: planned(farmerId, request);
		return toResponse(this.listings.get(this.listings.insert(farmerId, listing), farmerId));
	}

	private NewListing fromHarvest(long farmerId, CreateListingRequest request) {
		List<InvalidField> errors = new ArrayList<>();
		if (request.harvestId() == null) {
			errors.add(new InvalidField("harvestId", "Choose the harvest."));
		}
		// Refused, not ignored: a unit that differs from the harvest would change the
		// amount
		checkEmpty("cropCycleId", request.cropCycleId(), errors);
		checkEmpty("unitId", request.unitId(), errors);
		checkEmpty("readyDate", request.readyDate(), errors);
		throwIfAny(errors);
		HarvestStock harvest = this.harvests.commit(request.harvestId(), farmerId, request.quantity());
		return new NewListing(ListingKind.HARVESTED, harvest.harvestId(), null, harvest.cropId(), harvest.varietyId(),
				harvest.gradeId(), request.quantity(), harvest.unitId(), harvest.harvestDate(),
				districtOf(harvest.plotId(), farmerId));
	}

	private NewListing planned(long farmerId, CreateListingRequest request) {
		List<InvalidField> errors = new ArrayList<>();
		if (request.cropCycleId() == null) {
			errors.add(new InvalidField("cropCycleId", "Choose the crop."));
		}
		Optional<UnitResponse> unit = produceUnit(request.unitId());
		if (unit.isEmpty()) {
			errors.add(new InvalidField("unitId", "Choose a weight unit or pieces from the list."));
		}
		else if (!UnitRules.quantityFits(request.quantity(), unit.get().kind())) {
			errors.add(new InvalidField("quantity", "Enter a whole number of pieces."));
		}
		if (request.readyDate() == null || request.readyDate().isBefore(LocalDate.now(SRI_LANKA))) {
			errors.add(new InvalidField("readyDate", "Enter when it should be ready: today or later."));
		}
		checkEmpty("harvestId", request.harvestId(), errors);
		throwIfAny(errors);
		GrowingCrop crop = this.harvests.findGrowingCrop(request.cropCycleId(), farmerId)
			.orElseThrow(() -> new NotFoundException("Active crop"));
		return new NewListing(ListingKind.PLANNED, null, crop.cropCycleId(), crop.cropId(), crop.varietyId(), null,
				request.quantity(), request.unitId(), request.readyDate(), districtOf(crop.plotId(), farmerId));
	}

	/** Only the district, never the plot or farm: a listing is for other people. */
	private short districtOf(long plotId, long farmerId) {
		return this.farms.findOwnedPlot(plotId, farmerId).orElseThrow(() -> new NotFoundException("Plot")).districtId();
	}

	private Optional<UnitResponse> produceUnit(Short unitId) {
		return this.masterData.listUnits(false)
			.stream()
			.filter((unit) -> unitId != null && unit.id() == unitId && PRODUCE_KINDS.contains(unit.kind()))
			.findFirst();
	}

	private static void checkEmpty(String field, Object value, List<InvalidField> errors) {
		if (value != null) {
			errors.add(new InvalidField(field, "Leave this out for this kind of listing."));
		}
	}

	private static void throwIfAny(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
	}

	private static ListingResponse toResponse(ListingRow row) {
		return new ListingResponse(row.id(), row.kind(), row.cropId(), row.crop(), row.variety(), row.gradeCode(),
				row.quantityTotal(), row.quantityAvailable(), row.unit(), row.readyDate(), row.district(),
				row.status());
	}

}
