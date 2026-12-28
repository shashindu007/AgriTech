package lk.agritech.connect.shared.storage;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** Uploading, opening and removing files through the API (ATC-101). */
@IntegrationTest
@AutoConfigureMockMvc
class FileApiTests {

	private static final String FILES = "/api/shared/files";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private FileService service;

	private long owner;

	private long stranger;

	@BeforeEach
	void createUsers() {
		removeTestData();
		this.owner = user("files.owner@example.com");
		this.stranger = user("files.stranger@example.com");
	}

	@AfterEach
	void removeTestData() {
		this.jdbc.update("delete from files");
		this.jdbc.update("delete from users where email like 'files.%@example.com'");
	}

	@Test
	void linksForManyFilesLeaveOutTheOnesThatAreNotThere() {
		long first = idOf(upload(TestPhotos.phoneJpeg(8, 4, 1, ByteOrder.LITTLE_ENDIAN), "one.jpg"));

		assertThat(this.service.links(List.of(first, -1L))).containsOnlyKeys(first);
		assertThat(this.service.links(List.of())).isEmpty();
	}

	@Test
	void theOwnerUploadsAPhotoAndOpensItWithALink() {
		MvcTestResult uploaded = upload(TestPhotos.phoneJpeg(80, 40, 1, ByteOrder.LITTLE_ENDIAN), "field.jpg");
		assertThat(uploaded).hasStatus(HttpStatus.CREATED);
		long fileId = idOf(uploaded);

		MvcTestResult link = get(FILES + "/" + fileId, this.owner, "FARMER");
		assertThat(link).hasStatusOk();
		MvcTestResult photo = this.mvc.get().uri(urlOf(link)).exchange();

		assertThat(photo).hasStatusOk().hasContentType("image/jpeg");
		assertThat(new String(photo.getResponse().getContentAsByteArray(), StandardCharsets.ISO_8859_1))
			.doesNotContain("Exif", TestPhotos.HIDDEN_PLACE);
		assertThat(this.jdbc.queryForObject("select scan_status from files", String.class)).isEqualTo("CLEAN");
	}

	@Test
	void aProgramWithThePhotoNameIsRefused() {
		MvcTestResult result = upload("MZ this is a program".getBytes(StandardCharsets.US_ASCII), "photo.jpg");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FILE_TYPE_NOT_ALLOWED");
		assertThat(countFiles()).isZero();
	}

	@Test
	void aPhotoOver5MegabytesIsRefused() {
		MvcTestResult result = upload(new byte[FileService.MAX_BYTES + 1], "large.jpg");

		assertThat(result).hasStatus(HttpStatus.CONTENT_TOO_LARGE);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FILE_TOO_LARGE");
	}

	@Test
	void aStrangerGetsNoLinkButAnAdministratorDoes() {
		String file = FILES + "/" + idOf(upload(TestPhotos.jpeg(20, 20), "a.jpg"));

		assertThat(get(file, this.stranger, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.mvc.get().uri(file)).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(get(file, this.stranger, "ADMIN")).hasStatusOk();
	}

	@Test
	void aFileThatIsNotCheckedYetStaysHidden() {
		long fileId = idOf(upload(TestPhotos.jpeg(20, 20), "a.jpg"));
		this.jdbc.update("update files set scan_status = 'PENDING'");

		assertThat(get(FILES + "/" + fileId, this.owner, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.service.link(fileId)).isEmpty();
	}

	@Test
	void aLinkCannotBeChangedOrUsedLater() {
		String url = urlOf(get(FILES + "/" + idOf(upload(TestPhotos.jpeg(20, 20), "a.jpg")), this.owner, "FARMER"));

		assertThat(this.mvc.get().uri(url.replaceFirst("expires=\\d", "expires=9"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.mvc.get().uri(url.replaceFirst("signature=.", "signature=x"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.mvc.get().uri(url.replaceFirst("expires=\\d+", "expires=1"))).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theOwnerRemovesAFile() {
		String file = FILES + "/" + idOf(upload(TestPhotos.jpeg(20, 20), "a.jpg"));
		String url = urlOf(get(file, this.owner, "FARMER"));

		assertThat(this.mvc.delete().uri(file).header(HttpHeaders.AUTHORIZATION, token(this.stranger, "ADMIN")))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.mvc.delete().uri(file).header(HttpHeaders.AUTHORIZATION, token(this.owner, "FARMER")))
			.hasStatus(HttpStatus.NO_CONTENT);

		assertThat(countFiles()).isZero();
		assertThat(this.mvc.get().uri(url)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void otherModulesAcceptOnlyTheOwnersFilesForTheirPurpose() {
		long fileId = idOf(upload(TestPhotos.jpeg(20, 20), "a.jpg"));

		this.service.checkOwned(List.of(fileId), this.owner, FilePurpose.LISTING_PHOTO, "photoIds");
		this.service.checkOwned(List.of(), this.owner, FilePurpose.LISTING_PHOTO, "photoIds");
		assertThatExceptionOfType(InvalidInputException.class).isThrownBy(
				() -> this.service.checkOwned(List.of(fileId), this.stranger, FilePurpose.LISTING_PHOTO, "photoIds"));
		assertThatExceptionOfType(InvalidInputException.class).isThrownBy(() -> this.service.checkOwned(List.of(fileId),
				this.owner, FilePurpose.VERIFICATION_DOCUMENT, "photoIds"));
		assertThatExceptionOfType(InvalidInputException.class).isThrownBy(() -> this.service
			.checkOwned(List.of(fileId, 999_999L), this.owner, FilePurpose.LISTING_PHOTO, "photoIds"));
	}

	@Test
	void uploadsPerDayAreLimited() {
		this.jdbc.update("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key)
				select ?, 'LISTING_PHOTO', 'image/jpeg', 1, 'test-' || n from generate_series(1, 100) n
				""", this.owner);

		assertThat(upload(TestPhotos.jpeg(20, 20), "a.jpg")).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
	}

	private MvcTestResult upload(byte[] content, String name) {
		return this.mvc.post()
			.uri(FILES)
			.multipart()
			.file(new MockMultipartFile("file", name, "image/jpeg", content))
			.param("purpose", "LISTING_PHOTO")
			.header(HttpHeaders.AUTHORIZATION, token(this.owner, "FARMER"))
			.exchange();
	}

	private MvcTestResult get(String path, long userId, String role) {
		return this.mvc.get().uri(path).header(HttpHeaders.AUTHORIZATION, token(userId, role)).exchange();
	}

	private String token(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

	private long user(String email) {
		return this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash) values ('File Tester', ?, 'x') returning id
				""", Long.class, email);
	}

	private int countFiles() {
		return this.jdbc.queryForObject("select count(*) from files", Integer.class);
	}

	private static long idOf(MvcTestResult result) {
		return JsonPath.<Number>read(body(result), "$.fileId").longValue();
	}

	private static String urlOf(MvcTestResult result) {
		return JsonPath.read(body(result), "$.url");
	}

	private static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

}
