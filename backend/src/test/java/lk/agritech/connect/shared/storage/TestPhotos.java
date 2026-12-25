package lk.agritech.connect.shared.storage;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

/** Made-up photos for upload tests: the left half is red and the right half is blue. */
public final class TestPhotos {

	/** Text that a phone could write next to the pixels; it must never come back. */
	static final String HIDDEN_PLACE = "GPS-7.2917-80.6417";

	private TestPhotos() {
	}

	public static byte[] jpeg(int width, int height) {
		return encode(width, height, BufferedImage.TYPE_INT_RGB, "jpeg");
	}

	static byte[] png(int width, int height) {
		return encode(width, height, BufferedImage.TYPE_INT_ARGB, "png");
	}

	/** A JPEG as a phone makes it: with an EXIF block that holds a turn and a place. */
	static byte[] phoneJpeg(int width, int height, int orientation, ByteOrder order) {
		byte[] hidden = HIDDEN_PLACE.getBytes(StandardCharsets.US_ASCII);
		ByteBuffer tiff = ByteBuffer.allocate(8 + 2 + 2 * 12 + 4 + hidden.length).order(order);
		tiff.put(((order == ByteOrder.LITTLE_ENDIAN) ? "II" : "MM").getBytes(StandardCharsets.US_ASCII));
		tiff.putShort((short) 42).putInt(8).putShort((short) 2);
		// Tag 0x010E is a description: text, stored after the list of tags
		tiff.putShort((short) 0x010E).putShort((short) 2).putInt(hidden.length).putInt(38);
		tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
		tiff.putInt(0).put(hidden);

		byte[] plain = jpeg(width, height);
		ByteBuffer result = ByteBuffer.allocate(plain.length + 10 + tiff.capacity());
		result.put(plain, 0, 2).put((byte) 0xFF).put((byte) 0xE1).putShort((short) (8 + tiff.capacity()));
		result.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII)).put(tiff.array()).put(plain, 2, plain.length - 2);
		return result.array();
	}

	static BufferedImage read(byte[] photo) {
		try {
			return ImageIO.read(new ByteArrayInputStream(photo));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static byte[] encode(int width, int height, int type, String format) {
		BufferedImage image = new BufferedImage(width, height, type);
		Graphics2D graphics = image.createGraphics();
		graphics.setColor(Color.RED);
		graphics.fillRect(0, 0, width / 2, height);
		graphics.setColor(Color.BLUE);
		graphics.fillRect(width / 2, 0, width - width / 2, height);
		graphics.dispose();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try {
			ImageIO.write(image, format, bytes);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		return bytes.toByteArray();
	}

}
