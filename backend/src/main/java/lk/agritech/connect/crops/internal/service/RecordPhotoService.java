package lk.agritech.connect.crops.internal.service;

import java.util.List;

import lk.agritech.connect.crops.internal.repository.RecordPhotoQueries;
import lk.agritech.connect.crops.internal.repository.RecordPhotoQueries.Photo;
import lk.agritech.connect.crops.internal.repository.RecordPhotoQueries.PhotoRow;
import lk.agritech.connect.crops.internal.web.dto.AddPhotoRequest;
import lk.agritech.connect.crops.internal.web.dto.RecordPhotoResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.storage.FilePurpose;
import lk.agritech.connect.shared.storage.FileService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Photos of a crop, its farm work and its harvests (ATC-023). {@link CropCycleService}
 * checks that the cycle is the farmer's own: one of someone else is "not found" (404).
 */
@Service
public class RecordPhotoService {

	/** Also on the website: {@code MAX_PHOTOS} in {@code RecordPhotos.tsx}. */
	private static final int MAX_FOR_ONE_RECORD = 3;

	private static final String FILE_ID = "fileId";

	private static final String FINISHED = "This crop cycle is finished, so its photos cannot be changed.";

	private final CropCycleService cycles;

	private final RecordPhotoQueries photos;

	private final FileService files;

	RecordPhotoService(CropCycleService cycles, RecordPhotoQueries photos, FileService files) {
		this.cycles = cycles;
		this.photos = photos;
		this.files = files;
	}

	/**
	 * All photos of a cycle and its records, the oldest first. Also for a finished cycle.
	 * @throws NotFoundException when the cycle is not this owner's
	 */
	@Transactional(readOnly = true)
	public List<RecordPhotoResponse> list(long cycleId, long ownerId) {
		this.cycles.getForReading(cycleId, ownerId);
		return this.photos.list(cycleId).stream().map(RecordPhotoService::toResponse).toList();
	}

	/**
	 * Adds an uploaded photo to an active cycle, or to one piece of work or harvest of
	 * it.
	 * @throws NotFoundException when the cycle is not this owner's, or the work or
	 * harvest is not of this cycle (404)
	 * @throws InvalidInputException when the photo is not this owner's or is used already
	 * (400)
	 * @throws ConflictException when the cycle is finished or the record has 3 photos
	 * (409)
	 */
	@Transactional
	public RecordPhotoResponse add(long cycleId, long ownerId, AddPhotoRequest request) {
		this.cycles.get(cycleId, ownerId);
		Photo photo = new Photo(request.fileId(), request.caption(), request.activityId(), request.harvestId());
		if (photo.activityId() != null && photo.harvestId() != null) {
			throw invalid("harvestId", "Choose farm work or a harvest, not both.");
		}
		this.files.checkOwned(List.of(photo.fileId()), ownerId, FilePurpose.CROP_PHOTO, FILE_ID);
		lockActive(cycleId);
		checkRecord(cycleId, photo);
		long already = this.photos.list(cycleId).stream().filter((row) -> row.photo().isOfSameRecord(photo)).count();
		if (already >= MAX_FOR_ONE_RECORD) {
			throw new ConflictException("This record already has 3 photos. Remove one first.");
		}
		long id = this.photos.insert(cycleId, photo)
			.orElseThrow(() -> invalid(FILE_ID, "This photo is already used. Upload it again."));
		return toResponse(new PhotoRow(id, photo));
	}

	/**
	 * Takes a photo off its record. The website then deletes the file itself.
	 * @throws NotFoundException when the cycle is not this owner's or has no such photo
	 * (404)
	 * @throws ConflictException when the cycle is finished (409)
	 */
	@Transactional
	public void remove(long cycleId, long photoId, long ownerId) {
		this.cycles.get(cycleId, ownerId);
		lockActive(cycleId);
		if (!this.photos.delete(cycleId, photoId)) {
			throw new NotFoundException("Photo");
		}
	}

	private void lockActive(long cycleId) {
		if (!this.photos.lockActiveCycle(cycleId)) {
			throw new ConflictException(FINISHED);
		}
	}

	private void checkRecord(long cycleId, Photo photo) {
		if (photo.activityId() != null && !this.photos.hasActivity(cycleId, photo.activityId())) {
			throw new NotFoundException("Farm work");
		}
		if (photo.harvestId() != null && !this.photos.hasHarvest(cycleId, photo.harvestId())) {
			throw new NotFoundException("Harvest");
		}
	}

	private static InvalidInputException invalid(String field, String message) {
		return new InvalidInputException(List.of(new InvalidField(field, message)));
	}

	private static RecordPhotoResponse toResponse(PhotoRow row) {
		Photo photo = row.photo();
		return new RecordPhotoResponse(row.id(), photo.fileId(), photo.caption(), photo.activityId(),
				photo.harvestId());
	}

}
