package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.function.LongConsumer;
import net.minecraft.core.SectionPos;

/**
 * Remembers which sections of a chunk have points of interest for villagers. Nearly all have none, and Minecraft asks each of them. Theorem
 * 5
 * of docs/proof/world.md. After the storage columns of Lithium (LGPL-3.0, CaffeineMC).
 */
public final class PoiColumns {
	/** Implemented by {@code SectionStorage}. */
	public interface Holder {
		PoiColumns damascium$columns();
	}

	/** Set once a chunk has been read. From then on, a section without a bit has no points of interest. */
	private static final long READ = 1L << 63;
	private static final int MAX_SECTIONS = 63;

	/** By chunk, one bit per section from bottom to top. */
	private final Long2LongOpenHashMap sectionBits = new Long2LongOpenHashMap();
	private final int minSection;
	private final boolean fits;

	/** @param minSection the y coordinate of the lowest section */
	public PoiColumns(int minSection, int sectionCount) {
		this.minSection = minSection;
		fits = sectionCount <= MAX_SECTIONS;
	}

	private static long key(int x, int z) {
		return (long) z << 32 | x & 0xFFFFFFFFL;
	}

	/** Has to be called when the chunk has been read from its file, together with {@link #markSection} for each section with content. */
	public void markRead(int x, int z) {
		if (fits) {
			long key = key(x, z);
			sectionBits.put(key, sectionBits.get(key) | READ);
		}
	}

	/** @param section the position of a section that may have content from now on */
	public void markSection(long section) {
		if (fits) {
			long key = key(SectionPos.x(section), SectionPos.z(section));
			sectionBits.put(key, sectionBits.get(key) | 1L << SectionPos.y(section) - minSection);
		}
	}

	/**
	 * Calls the visitor with the positions of all marked sections from bottom to top.
	 *
	 * @return false if this chunk has not been read yet, so nothing is known about it
	 */
	public boolean visit(int x, int z, LongConsumer visitor) {
		long bits = sectionBits.get(key(x, z));
		if ((bits & READ) == 0) {
			return false;
		}
		for (bits &= ~READ; bits != 0; bits &= bits - 1) {
			visitor.accept(SectionPos.asLong(x, minSection + Long.numberOfTrailingZeros(bits), z));
		}
		return true;
	}
}
