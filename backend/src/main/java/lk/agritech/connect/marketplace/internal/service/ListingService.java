package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.crops.GrowingCrop;
import lk.agritech.connect.crops.HarvestStock;
import lk.agritech.connect.crops.HarvestsApi;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingOptions;
import lk.agritech.connect.marketplace.internal.domain.ListingStatus;
import lk.agritech.connect.marketplace.internal.repository.ListingPhotoQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.ListingRow;
import lk.agritech.connect.marketplace.internal.repository.ListingQueries.NewListing;
import lk.agritech.connect.marketplace.internal.web.dto.ChangeListingStatusRequest;
import lk.agritech.connect.marketplace.internal.web.dto.CreateListingRequest;
import lk.agritech.connect.marketplace.internal.web.dto.ListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSourcesResponse;
import lk.agritech.connect.marketplace.internal.web.dto.UpdateListingRequest;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.UnitResponse;
import lk.agritech.connect.shared.masterdata.UnitRules;
import lk.agritech.connect.shared.storage.FilePurpose;
import lk.agritech.connect.shared.storage.FileService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's produce listings (ATC-054, ATC-056). A listing comes from a recorded
 * harvest, or is marked as planned. The crops module checks that the harvest or crop is
 * the farmer's own.
 */
@Service
public class ListingService {

	static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	/** The same kinds of unit a harvest can have. */
	private static final Set<String> PRODUCE_KINDS = Set.of("WEIGHT", "COUNT");

	static final String WHOLE_PIECES = "Enter a whole number of pieces.";

	private static final String MINIMUM = "minOrderQuantity";

	private final ListingQueries listings;

	private final HarvestsApi harvests;

	private final FarmsApi farms;

	private final MasterDataService masterData;

	private static final String PHOTOS = "photoIds";

	private final ListingPhotoQueries photos;

	private final FileService files;

	ListingService(ListingQueries listings, HarvestsApi harvests, FarmsApi farms, MasterDataService masterData,
			ListingPhotoQueries photos, FileService files) {
		this.photos = photos;
		this.files = files;
		this.listings = listings;
		this.harvests = harvests;
		this.farms = farms;
		this.masterData = masterData;
	}

	/** The farmer's own listings in every status, the newest first. */
	@Transactional(readOnly = true)
	public List<ListingResponse> listMine(long farmerId) {
		List<ListingRow> rows = this.listings.list(farmerId);
		Map<Long, List<Long>> photoIds = this.photos.find(rows.stream().map(ListingRow::id).toList());
		return rows.stream().map((row) -> toResponse(row, photoIds.getOrDefault(row.id(), List.of()))).toList();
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
		long listingId = this.listings.insert(farmerId, listing);
		if (request.photoIds() != null) {
			savePhotos(listingId, farmerId, request.photoIds());
		}
		return response(listingId, farmerId);
	}

	/**
	 * Changes the quantity, what the farmer may add (ATC-055), and the ready date of
	 * planned produce (ATC-056). The harvest keeps more or less for the listing in the
	 * same transaction.
	 * @throws NotFoundException when the listing is not this farmer's (404)
	 * @throws InvalidInputException when a value does not fit (400)
	 * @throws ConflictException when the listing is not open or was changed in the
	 * meantime, or when too little of the harvest is left (409)
	 */
	@Transactional
	public ListingResponse update(long listingId, long farmerId, UpdateListingRequest request) {
		ListingRow now = lock(listingId, farmerId, request.version());
		if (!now.status().isOpen()) {
			throw new ConflictException("This listing is finished, so it cannot be changed.");
		}
		boolean planned = now.kind() == ListingKind.PLANNED;
		BigDecimal sold = now.quantityTotal().subtract(now.quantityAvailable());
		List<InvalidField> errors = new ArrayList<>();
		if (!UnitRules.quantityFits(request.quantity(), now.unitKind())) {
			errors.add(new InvalidField("quantity", WHOLE_PIECES));
		}
		else if (request.quantity().compareTo(sold) <= 0) {
			errors.add(new InvalidField("quantity", sold.stripTrailingZeros().toPlainString()
					+ " is already sold. Enter more than that, or close the listing."));
		}
		checkMinimum(request.options(), request.quantity(), errors);
		checkWholeMinimum(request.options(), now.unitKind(), errors);
		if (planned) {
			checkReadyDate(request.readyDate(), errors);
		}
		else {
			checkEmpty("readyDate", request.readyDate(), errors);
		}
		throwIfAny(errors);
		if (!planned) {
			moveStock(now, farmerId, request.quantity().subtract(now.quantityTotal()));
		}
		this.listings.update(listingId, request.quantity(), request.quantity().subtract(sold),
				planned ? request.readyDate() : now.readyDate(), request.options());
		if (request.photoIds() != null) {
			savePhotos(listingId, farmerId, request.photoIds());
		}
		return response(listingId, farmerId);
	}

	/**
	 * Publishes, pauses or closes a listing (ATC-056). Closing gives what is not sold
	 * back to the harvest. The listing keeps its numbers, so what was sold can still be
	 * seen.
	 * @throws NotFoundException when the listing is not this farmer's (404)
	 * @throws InvalidInputException when planned produce is published after its ready
	 * date (400)
	 * @throws ConflictException when the listing cannot move to this status or was
	 * changed in the meantime (409)
	 * @throws ApiException when planned produce is published after its crop is finished
	 * (409)
	 */
	@Transactional
	public ListingResponse changeStatus(long listingId, long farmerId, ChangeListingStatusRequest request) {
		ListingRow now = lock(listingId, farmerId, request.version());
		ListingStatus next = request.status();
		if (!now.status().canBecome(next)) {
			throw new ConflictException("A listing cannot go from " + now.status() + " to " + next + ".");
		}
		boolean planned = now.kind() == ListingKind.PLANNED;
		if (next == ListingStatus.ACTIVE && planned) {
			checkStillGrowing(now, farmerId);
		}
		if (next == ListingStatus.ACTIVE && planned && isPast(now.readyDate())) {
			throw new InvalidInputException(List.of(new InvalidField("readyDate",
					"The ready date has passed. Change it to today or later, then publish.")));
		}
		if (next == ListingStatus.CLOSED && !planned) {
			moveStock(now, farmerId, now.quantityAvailable().negate());
		}
		this.listings.updateStatus(listingId, next);
		return response(listingId, farmerId);
	}

	private ListingResponse response(long listingId, long farmerId) {
		return toResponse(this.listings.get(listingId, farmerId), this.photos.find(listingId));
	}

	/**
	 * Only the farmer's own photos, uploaded for a listing and not on another listing. An
	 * error takes back the whole change.
	 */
	private void savePhotos(long listingId, long farmerId, List<Long> photoIds) {
		if (Set.copyOf(photoIds).size() != photoIds.size()) {
			throw new InvalidInputException(List.of(new InvalidField(PHOTOS, "Add each photo only once.")));
		}
		this.files.checkOwned(photoIds, farmerId, FilePurpose.LISTING_PHOTO, PHOTOS);
		if (!photoIds.isEmpty() && this.photos.usedByAnotherListing(photoIds, listingId)) {
			throw new InvalidInputException(
					List.of(new InvalidField(PHOTOS, "A photo is on another listing. Upload it again.")));
		}
		this.photos.replace(listingId, photoIds);
	}

	/** The listing, when nobody changed it since the farmer opened it. */
	private ListingRow lock(long listingId, long farmerId, int version) {
		ListingRow listing = this.listings.findForUpdate(listingId, farmerId)
			.orElseThrow(() -> new NotFoundException("Listing"));
		if (listing.version() != version) {
			throw new ConflictException("This listing was changed in the meantime. Look at it again, then try again.");
		}
		return listing;
	}

	/**
	 * After the crop is finished the farmer lists the real harvest. Publishing the
	 * planned listing too would offer the same produce twice.
	 */
	private void checkStillGrowing(ListingRow listing, long farmerId) {
		if (this.harvests.findGrowingCrop(listing.cropCycleId(), farmerId).isEmpty()) {
			throw new ApiException(ErrorCode.CROP_FINISHED,
					"This crop is finished or its plot was removed. Close this listing and list your harvest instead.");
		}
	}

	/** Keeps more of the harvest for the listing, or gives back a part. */
	private void moveStock(ListingRow listing, long farmerId, BigDecimal difference) {
		if (difference.signum() > 0) {
			try {
				this.harvests.commit(listing.harvestId(), farmerId, difference);
			}
			catch (NotFoundException ex) {
				// The listing is there, but the harvest of a removed plot cannot give
				// more
				throw new ApiException(ErrorCode.PLOT_REMOVED,
						"The plot of this harvest was removed, so the quantity cannot go up. Keep it or lower it.");
			}
		}
		else if (difference.signum() < 0) {
			this.harvests.release(listing.harvestId(), difference.negate());
		}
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
		checkMinimum(request.options(), request.quantity(), errors);
		throwIfAny(errors);
		HarvestStock harvest = this.harvests.commit(request.harvestId(), farmerId, request.quantity());
		// The unit is known only now. An error here also takes back the commit.
		checkWholeMinimum(request.options(), unitKind(harvest.unitId()), errors);
		throwIfAny(errors);
		return new NewListing(ListingKind.HARVESTED, harvest.harvestId(), null, harvest.cropId(), harvest.varietyId(),
				harvest.gradeId(), request.quantity(), harvest.unitId(), harvest.harvestDate(),
				districtOf(harvest.plotId(), farmerId), request.options());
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
			errors.add(new InvalidField("quantity", WHOLE_PIECES));
		}
		checkMinimum(request.options(), request.quantity(), errors);
		unit.ifPresent((known) -> checkWholeMinimum(request.options(), known.kind(), errors));
		checkReadyDate(request.readyDate(), errors);
		checkEmpty("harvestId", request.harvestId(), errors);
		throwIfAny(errors);
		GrowingCrop crop = this.harvests.findGrowingCrop(request.cropCycleId(), farmerId)
			.orElseThrow(() -> new NotFoundException("Active crop"));
		return new NewListing(ListingKind.PLANNED, null, crop.cropCycleId(), crop.cropId(), crop.varietyId(), null,
				request.quantity(), request.unitId(), request.readyDate(), districtOf(crop.plotId(), farmerId),
				request.options());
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

	/** A harvest keeps its unit also after an administrator deactivates the unit. */
	private String unitKind(short unitId) {
		return this.masterData.listUnits(true)
			.stream()
			.filter((unit) -> unit.id() == unitId)
			.map(UnitResponse::kind)
			.findFirst()
			.orElseThrow();
	}

	private static void checkMinimum(ListingOptions options, BigDecimal quantity, List<InvalidField> errors) {
		BigDecimal minimum = options.minOrderQuantity();
		if (minimum != null && minimum.compareTo(quantity) > 0) {
			errors.add(new InvalidField(MINIMUM, "Enter the quantity you list, or less."));
		}
	}

	private static void checkWholeMinimum(ListingOptions options, String unitKind, List<InvalidField> errors) {
		BigDecimal minimum = options.minOrderQuantity();
		if (minimum != null && !UnitRules.quantityFits(minimum, unitKind)) {
			errors.add(new InvalidField(MINIMUM, WHOLE_PIECES));
		}
	}

	private static void checkReadyDate(LocalDate readyDate, List<InvalidField> errors) {
		if (readyDate == null || isPast(readyDate)) {
			errors.add(new InvalidField("readyDate", "Enter when it should be ready: today or later."));
		}
	}

	static boolean isPast(LocalDate date) {
		return date.isBefore(LocalDate.now(SRI_LANKA));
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

	static ListingResponse toResponse(ListingRow row, List<Long> photoIds) {
		return new ListingResponse(row.id(), row.kind(), row.cropId(), row.crop(), row.variety(), row.gradeCode(),
				row.quantityTotal(), row.quantityAvailable(), row.unitId(), row.unit(), row.readyDate(), row.district(),
				row.options().askingPricePerUnit(), row.options().minOrderQuantity(), row.options().deliveryOption(),
				row.status(), row.version(), photoIds);
	}

}
