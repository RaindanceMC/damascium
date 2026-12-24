package de.raindancer118.damascium.world;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * A {@link java.io.BufferedOutputStream} without locks, for a single thread. Java's own one, which Minecraft uses to write region files,
 * takes
 * a lock for each of the millions of small values in a saved chunk. The locks took 40 % of the time of saving. Lemma "region files" of
 * docs/proof/world.md.
 */
public final class BufferedOutput extends FilterOutputStream {
	private static final int BUFFER_BYTES = 8192;

	private final byte[] buffer = new byte[BUFFER_BYTES];
	private int size;

	public BufferedOutput(OutputStream out) {
		super(out);
	}

	@Override
	public void write(int value) throws IOException {
		if (size == buffer.length) {
			writeBuffer();
		}
		buffer[size++] = (byte) value;
	}

	@Override
	public void write(byte[] source, int offset, int length) throws IOException {
		if (length > buffer.length - size) {
			writeBuffer();
			if (length >= buffer.length) {
				out.write(source, offset, length);
				return;
			}
		}
		System.arraycopy(source, offset, buffer, size, length);
		size += length;
	}

	@Override
	public void flush() throws IOException {
		writeBuffer();
		out.flush();
	}

	private void writeBuffer() throws IOException {
		if (size > 0) {
			out.write(buffer, 0, size);
			size = 0;
		}
	}
}
