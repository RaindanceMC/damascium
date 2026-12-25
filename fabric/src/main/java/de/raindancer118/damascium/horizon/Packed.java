package de.raindancer118.damascium.horizon;

import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Makes bytes shorter. Minecraft would do that, too, but one tile after the other on the thread that writes them. */
final class Packed {
	/** Level 6 would save another 15 % on the disk, but take three times as long. */
	private static final int LEVEL = 3;

	private Packed() {}

	static byte[] pack(byte[] bytes) {
		var packer = new Deflater(LEVEL);
		try {
			packer.setInput(bytes);
			packer.finish();
			var packed = new byte[bytes.length / 2 + 64];
			int length = 0;
			while (!packer.finished()) {
				if (length == packed.length) {
					packed = Arrays.copyOf(packed, 2 * length);
				}
				length += packer.deflate(packed, length, packed.length - length);
			}
			return Arrays.copyOf(packed, length);
		} finally {
			packer.end();
		}
	}

	/** @throws IllegalArgumentException if nobody has packed so many bytes there */
	static byte[] open(byte[] packed, int size) {
		var opener = new Inflater();
		try {
			opener.setInput(packed);
			var bytes = new byte[size];
			for (int length = 0; length < size;) {
				int more = opener.inflate(bytes, length, size - length);
				if (more == 0) {
					throw new IllegalArgumentException("Only " + length + " of " + size + " bytes");
				}
				length += more;
			}
			return bytes;
		} catch (DataFormatException damaged) {
			throw new IllegalArgumentException(damaged);
		} finally {
			opener.end();
		}
	}
}
