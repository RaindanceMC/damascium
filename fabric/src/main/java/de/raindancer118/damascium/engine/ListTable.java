package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/** A table for the graphics card that is written anew for every list of what to draw, but often comes out the same. */
final class ListTable {
	private ByteBuffer next;
	private ByteBuffer given;
	/** Whether nobody has asked for the {@link #changes} of this list yet. */
	private boolean isNew;

	/** @param bytes how large it probably becomes */
	ListTable(int bytes) {
		next = buffer(bytes);
		given = buffer(bytes).limit(0);
	}

	private static ByteBuffer buffer(int bytes) {
		return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
	}

	/** @return zeros to fill in for the next list, until its {@link #changes} are taken */
	ByteBuffer begin(int bytes) {
		if (next.capacity() < bytes) {
			next = buffer(2 * bytes);
		}
		next.limit(bytes);
		MemoryUtil.memSet(next, 0);
		isNew = true;
		return next;
	}

	/** @return the whole table, or null if the graphics card already has it. A list may be drawn more than once. */
	@Nullable
	ByteBuffer changes() {
		if (!isNew) {
			return null;
		}
		isNew = false;
		if (next.equals(given)) {
			return null;
		}
		var written = next;
		next = given;
		given = written;
		return written;
	}
}
