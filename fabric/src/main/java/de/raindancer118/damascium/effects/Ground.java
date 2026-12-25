package de.raindancer118.damascium.effects;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * What is in the way of something small. Remembers for each particle the block it is in, because it mostly still is there in the next tick.
 */
final class Ground {
	static final byte FREE = 0;
	/** Something solid in the same block, so the exact place matters. */
	static final byte PARTLY = 1;
	static final byte FULL = 2;
	static final byte WATER = 3;
	static final byte LAVA = 4;

	private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

	static Level level;
	/** The height of what the last {@link #isBlocked} or {@link #surface} was about. */
	static double top;
	private static boolean inside;
	private static double insideX;
	private static double insideY;
	private static double insideZ;

	private Ground() {}

	static BlockState state(double x, double y, double z) {
		return level.getBlockState(POS.set(Mth.floor(x), Mth.floor(y), Mth.floor(z)));
	}

	/** Looks at the block a particle is in now if it is another one than before, and at the light there. */
	static byte look(Swarm swarm, int i) {
		int blockX = Mth.floor(swarm.x[i]);
		int blockY = Mth.floor(swarm.y[i]);
		int blockZ = Mth.floor(swarm.z[i]);
		long cell = BlockPos.asLong(blockX, blockY, blockZ);
		if (cell == swarm.cell[i]) {
			return swarm.medium[i];
		}
		POS.set(blockX, blockY, blockZ);
		var state = level.getBlockState(POS);
		byte medium = medium(state);
		swarm.cell[i] = cell;
		swarm.medium[i] = medium;
		if (medium != FULL) {
			swarm.light[i] = light(state);
		}
		return medium;
	}

	/** Has to look anew, because it may have changed. */
	static byte lookAgain(Swarm swarm, int i) {
		swarm.cell[i] = Long.MIN_VALUE;
		return look(swarm, i);
	}

	private static byte medium(BlockState state) {
		if (state.isAir()) {
			return FREE;
		}
		var shape = state.getCollisionShape(level, POS);
		if (shape == Shapes.block()) {
			return FULL;
		}
		if (!shape.isEmpty()) {
			return PARTLY;
		}
		var fluid = state.getFluidState();
		return fluid.isEmpty() ? FREE : fluid.is(FluidTags.LAVA) ? LAVA : WATER;
	}

	private static int light(BlockState state) {
		int packed = LevelRenderer.getLightColor(level, state, POS);
		return packed >> 4 & 15 | (packed >> 20 & 15) << 8;
	}

	static int light(double x, double y, double z) {
		return light(state(x, y, z));
	}

	/** @return whether the point is inside of something solid, {@link #top} is where that ends then */
	static boolean isBlocked(double x, double y, double z) {
		var state = state(x, y, z);
		if (state.isAir()) {
			return false;
		}
		var shape = state.getCollisionShape(level, POS);
		if (shape.isEmpty()) {
			return false;
		}
		if (shape == Shapes.block()) {
			top = POS.getY() + 1;
			return true;
		}
		insideX = x - POS.getX();
		insideY = y - POS.getY();
		insideZ = z - POS.getZ();
		inside = false;
		shape.forAllBoxes(Ground::check);
		top += POS.getY();
		return inside;
	}

	private static void check(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
		if (insideX >= fromX && insideX <= toX && insideY >= fromY && insideY <= toY && insideZ >= fromZ && insideZ <= toZ) {
			top = inside ? Math.max(top, toY) : toY;
			inside = true;
		}
	}

	/** Whether a particle has gone into something solid since it was looked at last. */
	static boolean hits(Swarm swarm, int i) {
		byte medium = look(swarm, i);
		if (medium == FULL) {
			top = Mth.floor(swarm.y[i]) + 1;
			return true;
		}
		return medium == PARTLY && isBlocked(swarm.x[i], swarm.y[i], swarm.z[i]);
	}

	/** @return whether the point is below the surface of a fluid, whose height is {@link #top} then */
	static boolean isInFluid(double x, double y, double z) {
		var fluid = state(x, y, z).getFluidState();
		if (fluid.isEmpty()) {
			return false;
		}
		top = POS.getY() + fluid.getHeight(level, POS);
		return y < top;
	}
}
