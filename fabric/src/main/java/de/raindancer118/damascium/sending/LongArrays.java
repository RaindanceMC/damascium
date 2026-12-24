package de.raindancer118.damascium.sending;

import io.netty.buffer.ByteBuf;
import java.nio.ByteBuffer;

/** Many numbers at once from and to a packet. Chunks consist of little else. docs/proof/sending.md, theorem 4. */
public final class LongArrays {
	/** Below that, one by one is faster. */
	private static final int LEAST = 16;
	private static final int MOST = 1 << 20;

	private LongArrays() {}

	/** @return false if nothing was written */
	public static boolean write(ByteBuf buffer, long[] numbers) {
		if (numbers.length < LEAST || numbers.length > MOST || buffer.isReadOnly()) {
			return false;
		}
		int bytes = numbers.length * Long.BYTES;
		buffer.ensureWritable(bytes);
		// It may have grown by another piece just now
		if (!buffer.hasArray() && buffer.nioBufferCount() != 1) {
			return false;
		}
		int start = buffer.writerIndex();
		(buffer.hasArray() ? inArray(buffer, start, bytes) : buffer.internalNioBuffer(start, bytes)).asLongBuffer().put(numbers);
		buffer.writerIndex(start + bytes);
		return true;
	}

	/**
	 * Reads how many there are, and then all of them.
	 * @return false if nothing was read
	 */
	public static boolean read(ByteBuf buffer, long[] numbers, int count) {
		int bytes = count * Long.BYTES;
		if (count != numbers.length || count < LEAST || count > MOST || buffer.readableBytes() < bytes) {
			return false;
		}
		int start = buffer.readerIndex();
		(buffer.hasArray() ? inArray(buffer, start, bytes) : buffer.nioBuffer(start, bytes)).asLongBuffer().get(numbers);
		buffer.readerIndex(start + bytes);
		return true;
	}

	@SuppressWarnings("deprecation") // The order is what matters here
	private static ByteBuffer inArray(ByteBuf buffer, int start, int bytes) {
		return ByteBuffer.wrap(buffer.array(), buffer.arrayOffset() + start, bytes).order(buffer.order());
	}
}
