package de.raindancer118.damascium.world;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Passes bytes on in large pieces. The stream of Java that Minecraft uses for that takes a lock for each of the millions of small
 * things in a saved chunk, although only one thread ever writes there. The locks took 40 % of the time of saving.
 */
public final class BufferedOutput extends FilterOutputStream {
	private final byte[] bytes = new byte[8192];
	private int size;

	public BufferedOutput(OutputStream out) {
		super(out);
	}

	@Override
	public void write(int value) throws IOException {
		if (size == bytes.length) {
			passOn();
		}
		bytes[size++] = (byte) value;
	}

	@Override
	public void write(byte[] from, int offset, int length) throws IOException {
		if (length > bytes.length - size) {
			passOn();
			if (length >= bytes.length) {
				out.write(from, offset, length);
				return;
			}
		}
		System.arraycopy(from, offset, bytes, size, length);
		size += length;
	}

	@Override
	public void flush() throws IOException {
		passOn();
		out.flush();
	}

	private void passOn() throws IOException {
		if (size > 0) {
			out.write(bytes, 0, size);
			size = 0;
		}
	}
}
