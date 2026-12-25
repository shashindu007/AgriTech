package lk.agritech.connect.shared.storage;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Reads how a phone was held when it took a photo. Phones save the pixels as the camera
 * sees them and write the turn next to them (EXIF tag 0x0112). We remove everything next
 * to the pixels, so the photo must be turned first.
 */
final class ExifOrientation {

	static final int NORMAL = 1;

	private static final int LARGEST = 8;

	private static final int ORIENTATION_TAG = 0x0112;

	private static final int APP1 = 0xE1;

	private static final int START_OF_SCAN = 0xDA;

	private static final byte[] EXIF_HEADER = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);

	private ExifOrientation() {
	}

	/**
	 * @param jpeg a JPEG file
	 * @return 1 to 8 as in the EXIF standard; 1 (not turned) when there is none or it
	 * cannot be read
	 */
	static int of(byte[] jpeg) {
		try {
			ByteBuffer file = ByteBuffer.wrap(jpeg);
			int position = 2;
			while (u8(file, position) == 0xFF) {
				int marker = u8(file, position + 1);
				if (marker == START_OF_SCAN) {
					return NORMAL;
				}
				int length = u16(file, position + 2);
				int content = position + 4;
				if (marker == APP1 && isExif(jpeg, content)) {
					int start = content + EXIF_HEADER.length;
					return orientation(file.slice(start, length - 2 - EXIF_HEADER.length));
				}
				position += 2 + length;
			}
			return NORMAL;
		}
		catch (IndexOutOfBoundsException ex) {
			// A damaged header: the pixels may still be fine
			return NORMAL;
		}
	}

	/** Looks through the first list of tags of a TIFF block. */
	private static int orientation(ByteBuffer tiff) {
		tiff.order((u8(tiff, 0) == 'I') ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
		int list = tiff.getInt(4);
		int tags = u16(tiff, list);
		for (int i = 0; i < tags; i++) {
			int tag = list + 2 + i * 12;
			if (u16(tiff, tag) == ORIENTATION_TAG) {
				int value = u16(tiff, tag + 8);
				return (value >= NORMAL && value <= LARGEST) ? value : NORMAL;
			}
		}
		return NORMAL;
	}

	private static boolean isExif(byte[] jpeg, int position) {
		for (int i = 0; i < EXIF_HEADER.length; i++) {
			if (jpeg[position + i] != EXIF_HEADER[i]) {
				return false;
			}
		}
		return true;
	}

	private static int u8(ByteBuffer buffer, int position) {
		return Byte.toUnsignedInt(buffer.get(position));
	}

	private static int u16(ByteBuffer buffer, int position) {
		return Short.toUnsignedInt(buffer.getShort(position));
	}

}
