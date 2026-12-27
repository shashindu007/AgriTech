package lk.agritech.connect.shared.storage;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Safe uploads for every module (ATC-101). The website uploads a photo first and gets its
 * ID; then it sends that ID to the module that uses the photo. That module:
 * <ol>
 * <li>calls {@link #checkOwned} before it saves the ID, so nobody can use a file of
 * someone else;</li>
 * <li>saves the ID with a foreign key to {@code files};</li>
 * <li>checks who may see the photo with its own rules, then calls {@link #link}.</li>
 * </ol>
 */
@Service
public class FileService {

	/** Also on the website: {@code MAX_FILE_BYTES} in {@code api/files.ts}. */
	static final int MAX_BYTES = 5 * 1024 * 1024;

	private static final Logger log = LoggerFactory.getLogger(FileService.class);

	private final FileQueries files;

	private final FileStorage storage;

	private final FileProperties properties;

	FileService(FileQueries files, FileStorage storage, FileProperties properties) {
		this.files = files;
		this.storage = storage;
		this.properties = properties;
	}

	/**
	 * Checks, cleans and saves a photo.
	 * @return the ID of the new file
	 */
	long upload(long ownerId, FilePurpose purpose, byte[] content) {
		if (content.length > MAX_BYTES) {
			throw new ApiException(ErrorCode.FILE_TOO_LARGE, "This photo is larger than 5 MB. Use a smaller one.");
		}
		if (this.files.uploadedToday(ownerId) >= this.properties.maxPerDay()) {
			throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "You uploaded many photos today. Try again tomorrow.");
		}
		byte[] photo = PhotoCleaner.clean(content);
		String key = UUID.randomUUID() + ".jpg";
		try {
			this.storage.store(key, PhotoCleaner.CONTENT_TYPE, photo);
		}
		catch (RuntimeException ex) {
			log.error("A file could not be stored", ex);
			throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Photos cannot be saved now. Try again later.");
		}
		try {
			return this.files.insert(ownerId, purpose, PhotoCleaner.CONTENT_TYPE, photo.length, key);
		}
		catch (RuntimeException ex) {
			removeContent(key);
			throw ex;
		}
	}

	/**
	 * Checks that these files can be used by this user for this purpose. Call it before
	 * saving their IDs.
	 * @param field the request field with the IDs, for the error message
	 * @throws InvalidInputException when one is missing, someone else's or for another
	 * purpose (400)
	 */
	public void checkOwned(Collection<Long> fileIds, long ownerId, FilePurpose purpose, String field) {
		Set<Long> ids = Set.copyOf(fileIds);
		if (!ids.isEmpty() && this.files.countOwned(ids, ownerId, purpose) != ids.size()) {
			throw new InvalidInputException(
					List.of(new InvalidField(field, "A photo is no longer there. Upload it again.")));
		}
	}

	/**
	 * A link to show a file for a few minutes. <strong>It does not check who is
	 * asking</strong>: the calling module must do that first with its own rules.
	 * @return empty when there is no such file, or it has not been checked yet
	 */
	public Optional<FileLink> link(long fileId) {
		return this.files.find(fileId).map((file) -> link(file.storageKey()));
	}

	/**
	 * Links for many files at once, such as the photos of a list. Like
	 * {@link #link(long)}, <strong>it does not check who is asking</strong>.
	 * @return links by file ID; a file that is not there or not checked yet is left out
	 */
	public Map<Long, FileLink> links(Collection<Long> fileIds) {
		if (fileIds.isEmpty()) {
			return Map.of();
		}
		return this.files.findKeys(fileIds)
			.entrySet()
			.stream()
			.collect(Collectors.toMap(Map.Entry::getKey, (file) -> link(file.getValue())));
	}

	/**
	 * @param anyOwner whether the user may also see files of others (an administrator)
	 * @throws NotFoundException when there is no such file or it is someone else's (404)
	 */
	FileLink linkFor(long fileId, long userId, boolean anyOwner) {
		return this.files.find(fileId)
			.filter((file) -> anyOwner || file.ownerId() == userId)
			.map((file) -> link(file.storageKey()))
			.orElseThrow(FileService::notFound);
	}

	/**
	 * Removes a file that is not used by any record.
	 * @throws NotFoundException when it is not this user's (404)
	 * @throws ConflictException when a record uses it (409)
	 */
	void delete(long fileId, long ownerId) {
		String key;
		try {
			key = this.files.delete(fileId, ownerId).orElseThrow(FileService::notFound);
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("This photo is used by one of your records.");
		}
		removeContent(key);
	}

	private FileLink link(String key) {
		// Whole seconds, because the link itself has no smaller parts
		Instant expiresAt = Instant.now().plus(this.properties.linkLifetime()).truncatedTo(ChronoUnit.SECONDS);
		return new FileLink(this.storage.link(key, expiresAt), expiresAt);
	}

	/** Nobody can reach the content without its row, so a failure here is only logged. */
	private void removeContent(String key) {
		try {
			this.storage.delete(key);
		}
		catch (RuntimeException ex) {
			log.warn("The content of a removed file is still in the storage", ex);
		}
	}

	private static NotFoundException notFound() {
		return new NotFoundException("File");
	}

}
