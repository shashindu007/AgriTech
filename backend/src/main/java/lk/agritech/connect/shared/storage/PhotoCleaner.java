package lk.agritech.connect.shared.storage;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

/**
 * Makes a new JPEG from the pixels of an uploaded photo. Everything else in the file is
 * left behind: the place where it was taken (GPS), the phone's details, and anything
 * hidden in it. A file that is not really a JPEG or PNG photo is refused, whatever its
 * name says.
 */
final class PhotoCleaner {

	static final String CONTENT_TYPE = "image/jpeg";

	/** The longest side of a saved photo: sharp enough to read a scanned document. */
	static final int MAX_EDGE = 2048;

	/**
	 * Checked before the pixels are unpacked. A tiny file can claim to be a huge picture
	 * and fill the memory of the server.
	 */
	static final long MAX_PIXELS = 50_000_000;

	private static final float QUALITY = 0.88f;

	private PhotoCleaner() {
	}

	/**
	 * @param upload the file as uploaded
	 * @return a new JPEG, turned the right way up and at most {@link #MAX_EDGE} on its
	 * longest side
	 * @throws ApiException {@code FILE_TYPE_NOT_ALLOWED} or {@code FILE_UNREADABLE}
	 */
	static byte[] clean(byte[] upload) {
		boolean jpeg = startsWith(upload, 0xFF, 0xD8, 0xFF);
		if (!jpeg && !startsWith(upload, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
			throw new ApiException(ErrorCode.FILE_TYPE_NOT_ALLOWED, "Choose a JPEG or PNG photo.");
		}
		try {
			BufferedImage pixels = read(upload, jpeg ? "jpeg" : "png");
			return write(redraw(pixels, jpeg ? ExifOrientation.of(upload) : ExifOrientation.NORMAL));
		}
		catch (IOException | IllegalArgumentException | IndexOutOfBoundsException | IllegalStateException
				| NegativeArraySizeException ex) {
			// Java's image readers throw all of these for a damaged file
			throw unreadable();
		}
	}

	private static BufferedImage read(byte[] upload, String format) throws IOException {
		ImageReader reader = ImageIO.getImageReadersByFormatName(format).next();
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
			reader.setInput(input, true, true);
			int width = reader.getWidth(0);
			int height = reader.getHeight(0);
			if ((long) width * height > MAX_PIXELS) {
				throw new ApiException(ErrorCode.FILE_TOO_LARGE, "This photo has too many pixels. Use a smaller one.");
			}
			// Skip pixels while reading a large photo, so it never needs much memory
			int step = Math.max(1, Math.max(width, height) / (2 * MAX_EDGE));
			ImageReadParam param = reader.getDefaultReadParam();
			param.setSourceSubsampling(step, step, 0, 0);
			return reader.read(0, param);
		}
		finally {
			reader.dispose();
		}
	}

	private static BufferedImage redraw(BufferedImage pixels, int orientation) {
		int width = pixels.getWidth();
		int height = pixels.getHeight();
		double scale = Math.min(1, (double) MAX_EDGE / Math.max(width, height));
		boolean onItsSide = orientation >= 5;
		int newWidth = scaled(onItsSide ? height : width, scale);
		int newHeight = scaled(onItsSide ? width : height, scale);

		BufferedImage result = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = result.createGraphics();
		try {
			// JPEG has no transparency
			graphics.setColor(Color.WHITE);
			graphics.fillRect(0, 0, newWidth, newHeight);
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			AffineTransform transform = AffineTransform.getScaleInstance(scale, scale);
			transform.concatenate(turn(orientation, width, height));
			graphics.drawImage(pixels, transform, null);
		}
		finally {
			graphics.dispose();
		}
		return result;
	}

	/** The turn or mirror that puts a photo with this EXIF orientation upright. */
	private static AffineTransform turn(int orientation, int width, int height) {
		return switch (orientation) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
			case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
			case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
			case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
			case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
			default -> new AffineTransform();
		};
	}

	private static byte[] write(BufferedImage photo) throws IOException {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
			ImageWriteParam param = writer.getDefaultWriteParam();
			param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			param.setCompressionQuality(QUALITY);
			writer.setOutput(output);
			writer.write(null, new IIOImage(photo, null, null), param);
		}
		finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	private static int scaled(int length, double scale) {
		return Math.max(1, (int) Math.round(length * scale));
	}

	private static boolean startsWith(byte[] content, int... first) {
		if (content.length < first.length) {
			return false;
		}
		for (int i = 0; i < first.length; i++) {
			if (Byte.toUnsignedInt(content[i]) != first[i]) {
				return false;
			}
		}
		return true;
	}

	private static ApiException unreadable() {
		return new ApiException(ErrorCode.FILE_UNREADABLE, "This photo is damaged. Choose another one.");
	}

}
