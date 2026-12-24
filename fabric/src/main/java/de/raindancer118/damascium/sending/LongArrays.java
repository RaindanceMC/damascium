package de.raindancer118.damascium.sending;

import io.netty.buffer.ByteBuf;
import java.nio.ByteBuffer;

/**
 * Moves all numbers of an array into or out of a packet at once, where Minecraft checks the buffer again for each one. Chunks consist of
 * little else. Theorem 4 of docs/proof/sending.md.
 */
public final class LongArrays {
	/** Below that, one by one is faster. */
	private static final int MIN_LENGTH = 16;
	/** Keeps the number of bytes far below the limit of an int. */
	private static final int MAX_LENGTH = 1 << 20;

	private LongArrays() {}

	/** @return false if nothing was written */
	public static boolean write(ByteBuf buffer, long[] numbers) {
		if (numbers.length < MIN_LENGTH || numbers.length > MAX_LENGTH || buffer.isReadOnly()) {
			return false;
		}
		int bytes = numbers.length * Long.BYTES;
		buffer.ensureWritable(bytes);
		// Asked only now, because growing may have added another piece
		if (!buffer.hasArray() && buffer.nioBufferCount() != 1) {
			return false;
		}
		int start = buffer.writerIndex();
		var target = buffer.hasArray() ? wrapArray(buffer, start, bytes) : buffer.internalNioBuffer(start, bytes);
		target.asLongBuffer().put(numbers);
		buffer.writerIndex(start + bytes);
		return true;
	}

	/**
	 * @param count how many numbers the packet has, as it says itself
	 * @return false if nothing was read
	 */
	public static boolean read(ByteBuf buffer, long[] numbers, int count) {
		int bytes = count * Long.BYTES;
		if (count != numbers.length || count < MIN_LENGTH || count > MAX_LENGTH || buffer.readableBytes() < bytes) {
			return false;
		}
		int start = buffer.readerIndex();
		var source = buffer.hasArray() ? wrapArray(buffer, start, bytes) : buffer.nioBuffer(start, bytes);
		source.asLongBuffer().get(numbers);
		buffer.readerIndex(start + bytes);
		return true;
	}

	@SuppressWarnings("deprecation") // The order of the bytes is what matters here
	private static ByteBuffer wrapArray(ByteBuf buffer, int start, int bytes) {
		return ByteBuffer.wrap(buffer.array(), buffer.arrayOffset() + start, bytes).order(buffer.order());
	}
}
