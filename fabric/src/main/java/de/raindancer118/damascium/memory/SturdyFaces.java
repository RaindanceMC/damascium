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
 * Which sides of a block carry something. Minecraft cuts and joins shapes for that, 18 times for each of 26,000 states, at every
 * start and whenever a world opens. The answer depends on nothing but the supporting shape, and there are only a few hundred of those.
 * docs/proof/start.md, theorem 2.
 */
public final class SturdyFaces {
	private static final Direction[] SIDES = Direction.values();
	private static final SupportType[] TYPES = SupportType.values();
	/** By identity, shapes do not override equals. */
	private static final Map<VoxelShape, Integer> KNOWN = new ConcurrentHashMap<>();

	private SturdyFaces() {
	}

	/** One bit for each side and type, see {@link #bit}. */
	public static int of(BlockState state, BlockGetter level, BlockPos pos) {
		var shape = state.getBlockSupportShape(level, pos);
		var known = KNOWN.get(shape);
		if (known == null) {
			known = KNOWN.computeIfAbsent(ShapePool.intern(shape), same -> ask(state, level, pos));
			KNOWN.put(shape, known);
		}
		return known;
	}

	public static int bit(Direction side, SupportType type) {
		return 1 << side.ordinal() * TYPES.length + type.ordinal();
	}

	private static int ask(BlockState state, BlockGetter level, BlockPos pos) {
		int answers = 0;
		for (var side : SIDES) {
			for (var type : TYPES) {
				answers |= type.isSupporting(state, level, pos, side) ? bit(side, type) : 0;
			}
		}
		return answers;
	}

	/** The states keep the answers, so nobody asks again until all of them are worked out anew. */
	public static void clear() {
		KNOWN.clear();
	}
}
