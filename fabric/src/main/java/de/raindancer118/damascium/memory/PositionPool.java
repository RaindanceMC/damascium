package de.raindancer118.damascium.memory;

import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;

/**
 * Shares equal positions between the parts of villages and other buildings. These consist of 190,000 blocks, each with its distance from
 * the corner, so nearly all positions come up many times.
 */
public final class PositionPool {
	/** Only positions between 0 and 31 are shared, which covers nearly all parts. */
	private static final int BITS_PER_AXIS = 5;
	private static final AtomicReferenceArray<BlockPos> KNOWN = new AtomicReferenceArray<>(1 << 3 * BITS_PER_AXIS);

	private PositionPool() {}

	/** @return a position that others may have too */
	public static BlockPos of(int x, int y, int z) {
		if ((x | y | z) >>> BITS_PER_AXIS != 0) {
			return new BlockPos(x, y, z);
		}
		int index = (x << BITS_PER_AXIS | y) << BITS_PER_AXIS | z;
		var known = KNOWN.get(index);
		if (known == null) {
			known = new BlockPos(x, y, z);
			KNOWN.set(index, known);
		}
		return known;
	}
}
