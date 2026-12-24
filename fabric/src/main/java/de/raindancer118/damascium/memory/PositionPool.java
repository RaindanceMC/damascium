package de.raindancer118.damascium.memory;

import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;

/**
 * The parts of villages and other buildings consist of 190,000 blocks counted from their corner, so nearly all positions come up many
 * times.
 */
public final class PositionPool {
	private static final int BITS = 5;
	private static final AtomicReferenceArray<BlockPos> KNOWN = new AtomicReferenceArray<>(1 << 3 * BITS);

	private PositionPool() {}

	public static BlockPos of(int x, int y, int z) {
		if ((x | y | z) >>> BITS != 0) {
			return new BlockPos(x, y, z);
		}
		int place = (x << BITS | y) << BITS | z;
		var known = KNOWN.get(place);
		if (known == null) {
			known = new BlockPos(x, y, z);
			KNOWN.set(place, known);
		}
		return known;
	}
}
