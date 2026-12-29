package lk.agritech.connect.shared.storage;

import java.nio.file.Path;
import java.time.Duration;

import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** What happens to an upload when a service behind it does not work (ATC-103). */
class FileServiceTests {

	private static final long OWNER = 7;

	private final FileQueries files = mock(FileQueries.class);

	private final FileStorage storage = mock(FileStorage.class);

	private final FileService service = new FileService(this.files, this.storage, new FileProperties(
			Duration.ofMinutes(10), 100, Path.of("target/files"), new FileProperties.R2("", "", "", "")));

	@Test
	void savesNoRecordOfAPhotoWhenTheStorageIsDown() {
		willThrow(new IllegalStateException("Test storage is down")).given(this.storage)
			.store(anyString(), anyString(), any());

		assertThatExceptionOfType(ApiException.class)
			.isThrownBy(() -> this.service.upload(OWNER, FilePurpose.LISTING_PHOTO, TestPhotos.jpeg(20, 10)))
			.satisfies((ex) -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));

		verify(this.files, never()).insert(anyLong(), any(), anyString(), anyInt(), anyString());
	}

	@Test
	void leavesNoPhotoBehindWhenItsRecordCannotBeSaved() {
		given(this.files.insert(anyLong(), any(), anyString(), anyInt(), anyString()))
			.willThrow(new IllegalStateException("Test database is down"));

		assertThatIllegalStateException()
			.isThrownBy(() -> this.service.upload(OWNER, FilePurpose.LISTING_PHOTO, TestPhotos.jpeg(20, 10)));

		verify(this.storage).delete(anyString());
	}

}
