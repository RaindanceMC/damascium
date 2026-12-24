package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.function.LongConsumer;
import net.minecraft.core.SectionPos;

/**
 * Which sections of a chunk have places villagers care about. Nearly all have none, and Minecraft asks each of them.
 * See docs/proof/world.md, theorem 5. After the storage columns of Lithium (LGPL-3.0, CaffeineMC).
 */
public final class PoiColumns {
	public interface Holder {
		PoiColumns damascium$columns();
	}

	/** The chunk has been read, so whatever is not marked is not there. */
	private static final long READ = 1L << 63;
	private static final int MOST = 63;

	private final Long2LongOpenHashMap marks = new Long2LongOpenHashMap();
	private final int bottom;
	private final boolean fits;

	/** @param bottom the lowest section, as a number of sections */
	public PoiColumns(int bottom, int count) {
		this.bottom = bottom;
		fits = count <= MOST;
	}

	private static long chunk(int x, int z) {
		return (long) z << 32 | x & 0xFFFFFFFFL;
	}

	/** The chunk is read, and nothing is known to be in it yet. */
	public void read(int x, int z) {
		if (fits) {
			long chunk = chunk(x, z);
			marks.put(chunk, marks.get(chunk) | READ);
		}
	}

	public void mark(long section) {
		if (fits) {
			long chunk = chunk(SectionPos.x(section), SectionPos.z(section));
			marks.put(chunk, marks.get(chunk) | 1L << SectionPos.y(section) - bottom);
		}
	}

	/**
	 * Names the marked sections from bottom to top.
	 * @return false if nothing is known about this chunk
	 */
	public boolean visit(int x, int z, LongConsumer visitor) {
		long mark = marks.get(chunk(x, z));
		if ((mark & READ) == 0) {
			return false;
		}
		for (mark &= ~READ; mark != 0; mark &= mark - 1) {
			visitor.accept(SectionPos.asLong(x, bottom + Long.numberOfTrailingZeros(mark), z));
		}
		return true;
	}
}
