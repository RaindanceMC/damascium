package de.raindancer118.damascium.memory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Remembers which sides of a shape can carry something. Minecraft cuts and joins shapes to find out, 18 times for each of 26,000 states, at
 * every start and whenever a world opens. The answer depends on nothing but the supporting shape, and there are only a few hundred of
 * those. Theorem 2 of docs/proof/start.md.
 */
public final class SturdyFaces {
	private static final Direction[] SIDES = Direction.values();
	private static final SupportType[] TYPES = SupportType.values();
	/** By identity, because shapes do not override equals. */
	private static final Map<VoxelShape, Integer> BITS_BY_SHAPE = new ConcurrentHashMap<>();

	private SturdyFaces() {}

	/** @return one bit for each side and type, see {@link #bit} */
	public static int of(BlockState state, BlockGetter level, BlockPos pos) {
		var shape = state.getBlockSupportShape(level, pos);
		var known = BITS_BY_SHAPE.get(shape);
		if (known == null) {
			known = BITS_BY_SHAPE.computeIfAbsent(ShapePool.intern(shape), key -> computeBits(state, level, pos));
			BITS_BY_SHAPE.put(shape, known);
		}
		return known;
	}

	public static int bit(Direction side, SupportType type) {
		return 1 << side.ordinal() * TYPES.length + type.ordinal();
	}

	private static int computeBits(BlockState state, BlockGetter level, BlockPos pos) {
		int bits = 0;
		for (var side : SIDES) {
			for (var type : TYPES) {
				bits |= type.isSupporting(state, level, pos, side) ? bit(side, type) : 0;
			}
		}
		return bits;
	}

	/** For the end of the computation. The states keep the answers, so nobody asks again until all of them are computed anew. */
	public static void clear() {
		BITS_BY_SHAPE.clear();
	}
}
