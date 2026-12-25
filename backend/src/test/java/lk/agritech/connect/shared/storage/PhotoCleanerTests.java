package lk.agritech.connect.shared.storage;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** What is kept and what is removed from an uploaded photo (ATC-101). */
class PhotoCleanerTests {

	@Test
	void removesThePlaceAndEverythingElseNextToThePixels() {
		byte[] upload = TestPhotos.phoneJpeg(80, 40, 1, ByteOrder.LITTLE_ENDIAN);
		assertThat(text(upload)).contains("Exif", TestPhotos.HIDDEN_PLACE);

		assertThat(text(PhotoCleaner.clean(upload))).doesNotContain("Exif", TestPhotos.HIDDEN_PLACE);
	}

	@Test
	void removesWhatIsHiddenAfterThePhoto() {
		byte[] photo = TestPhotos.jpeg(20, 20);
		byte[] script = "<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII);
		byte[] upload = ByteBuffer.allocate(photo.length + script.length).put(photo).put(script).array();

		assertThat(text(PhotoCleaner.clean(upload))).doesNotContain("script");
	}

	/** Where the red half of the photo is after it is turned the right way up. */
	@ParameterizedTest
	@CsvSource({ "1, LEFT", "2, RIGHT", "3, RIGHT", "4, LEFT", "5, TOP", "6, TOP", "7, BOTTOM", "8, BOTTOM" })
	void turnsAPhotoTheRightWayUp(int orientation, String redSide) {
		for (ByteOrder order : new ByteOrder[] { ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN }) {
			BufferedImage photo = TestPhotos.read(PhotoCleaner.clean(TestPhotos.phoneJpeg(80, 40, orientation, order)));

			boolean onItsSide = orientation >= 5;
			assertThat(photo.getWidth()).isEqualTo(onItsSide ? 40 : 80);
			assertThat(photo.getHeight()).isEqualTo(onItsSide ? 80 : 40);
			assertThat(redSide(photo)).isEqualTo(redSide);
		}
	}

	@Test
	void aPngBecomesAJpeg() {
		byte[] cleaned = PhotoCleaner.clean(TestPhotos.png(30, 10));

		assertThat(cleaned).startsWith(0xFF, 0xD8, 0xFF);
		assertThat(TestPhotos.read(cleaned).getWidth()).isEqualTo(30);
	}

	@Test
	void makesALargePhotoSmaller() {
		BufferedImage photo = TestPhotos.read(PhotoCleaner.clean(TestPhotos.jpeg(9000, 3000)));

		assertThat(photo.getWidth()).isEqualTo(PhotoCleaner.MAX_EDGE);
		assertThat(photo.getHeight()).isBetween(682, 684);
		assertThat(redSide(photo)).isEqualTo("LEFT");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "MZ program", "%PDF-1.7", "<svg xmlns='http://www.w3.org/2000/svg'/>", "GIF89a" })
	void refusesOtherKindsOfFiles(String content) {
		assertRefused(content.getBytes(StandardCharsets.US_ASCII), ErrorCode.FILE_TYPE_NOT_ALLOWED);
	}

	@Test
	void refusesADamagedPhoto() {
		assertRefused(Arrays.copyOf(TestPhotos.png(50, 50), 60), ErrorCode.FILE_UNREADABLE);
		assertRefused(Arrays.copyOf(TestPhotos.jpeg(50, 50), 10), ErrorCode.FILE_UNREADABLE);
	}

	/** A few bytes that claim to be 60,000 x 60,000 pixels would need 10 GB of memory. */
	@Test
	void refusesATinyFileThatClaimsToBeHuge() {
		byte[] png = TestPhotos.png(10, 10);
		ByteBuffer.wrap(png).putInt(16, 60_000).putInt(20, 60_000);

		assertRefused(png, ErrorCode.FILE_TOO_LARGE);
	}

	@Test
	void aDamagedExifBlockDoesNotStopThePhoto() {
		byte[] upload = TestPhotos.phoneJpeg(80, 40, 6, ByteOrder.BIG_ENDIAN);
		// The address of the list of tags points far outside the file
		ByteBuffer.wrap(upload).putInt(2 + 10 + 4, Integer.MAX_VALUE);

		assertThat(ExifOrientation.of(upload)).isEqualTo(ExifOrientation.NORMAL);
		assertThat(PhotoCleaner.clean(upload)).isNotEmpty();
	}

	private static void assertRefused(byte[] upload, ErrorCode code) {
		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> PhotoCleaner.clean(upload))
			.satisfies((ex) -> assertThat(ex.code()).isEqualTo(code));
	}

	private static String redSide(BufferedImage photo) {
		int right = photo.getWidth() - 1;
		int bottom = photo.getHeight() - 1;
		boolean topLeft = red(photo, 0, 0);
		boolean topRight = red(photo, right, 0);
		boolean bottomLeft = red(photo, 0, bottom);
		boolean bottomRight = red(photo, right, bottom);
		if (topLeft && topRight && !bottomLeft && !bottomRight) {
			return "TOP";
		}
		if (bottomLeft && bottomRight && !topLeft && !topRight) {
			return "BOTTOM";
		}
		if (topLeft && bottomLeft && !topRight && !bottomRight) {
			return "LEFT";
		}
		return (topRight && bottomRight && !topLeft && !bottomLeft) ? "RIGHT" : "MIXED";
	}

	private static boolean red(BufferedImage photo, int x, int y) {
		Color color = new Color(photo.getRGB(x, y));
		return color.getRed() > color.getBlue();
	}

	private static String text(byte[] file) {
		return new String(file, StandardCharsets.ISO_8859_1);
	}

}
