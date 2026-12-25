package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;

/** Water runs off the edges of roofs while it rains, and for a while after that. */
final class Eaves implements Source {
	private static final int REACH = 20;
	private static final int WIDTH = 2 * REACH + 1;
	private static final int ROWS_PER_TICK = 2;
	/** In ticks. */
	private static final float SOAKING = 300;
	private static final float DRYING = 500;

	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	/** Blocks at the edge of a roof, from the last time everything was looked at, and what has been found since. */
	private LongArrayList edges = new LongArrayList();
	private LongArrayList found = new LongArrayList();
	private int row;
	private float wet;

	@Override
	public boolean isOn(Settings settings) {
		return settings.roofDrops;
	}

	@Override
	public void tick(Here here) {
		wet = Math.clamp(wet + (here.rain > 0.2F ? 1 / SOAKING : -1 / DRYING), 0, 1);
		if (wet <= 0) {
			edges.clear();
			found.clear();
			row = 0;
			return;
		}
		for (int i = 0; i < ROWS_PER_TICK; i++) {
			search(here, Mth.floor(here.z) - REACH + row);
			if (++row == WIDTH) {
				row = 0;
				var before = edges;
				edges = found;
				found = before;
				found.clear();
			}
		}
		if (!edges.isEmpty()) {
			for (int times = Math.min(40, Chance.times(edges.size() * 0.1F * wet * here.amount)); times > 0; times--) {
				drip(here, pos.set(edges.getLong(Chance.below(edges.size()))));
			}
		}
	}

	private static int height(Here here, int x, int z) {
		return here.roofs.height(x, z);
	}

	private void search(Here here, int z) {
		int middle = Mth.floor(here.x);
		for (int x = middle - REACH; x <= middle + REACH; x++) {
			int height = height(here, x, z);
			if (Math.abs(height - here.y) > 2 * REACH || height(here, x - 1, z) > height - 2 && height(here, x + 1, z) > height - 2
					&& height(here, x, z - 1) > height - 2 && height(here, x, z + 1) > height - 2) {
				continue;
			}
			var state = here.level.getBlockState(pos.set(x, height - 1, z));
			// Of a wall the water runs down without dripping
			boolean isRoof = state.getBlock() instanceof StairBlock || state.getBlock() instanceof SlabBlock
					|| here.level.getBlockState(pos.move(0, -1, 0)).isAir();
			if (isRoof && state.getFluidState().isEmpty() && here.roofs.rains(x, z)) {
				found.add(BlockPos.asLong(x, height - 1, z));
			}
		}
	}

	private void drip(Here here, BlockPos.MutableBlockPos pos) {
		var state = here.level.getBlockState(pos);
		var side = Direction.from2DDataValue(Chance.below(4));
		var shape = state.getCollisionShape(here.level, pos);
		if (shape.isEmpty() || state.getBlock() instanceof LeavesBlock && !Chance.happens(0.3F)
				|| height(here, pos.getX() + side.getStepX(), pos.getZ() + side.getStepZ()) > pos.getY() - 1) {
			return;
		}
		double along = Chance.around(0.5F);
		double x = pos.getX() + 0.5 + side.getStepX() * 0.54 + side.getStepZ() * along;
		double y = pos.getY() + shape.min(Direction.Axis.Y) + 0.04;
		double z = pos.getZ() + 0.5 + side.getStepZ() * 0.54 + side.getStepX() * along;
		var swarm = Effects.SOFT;
		int i = swarm.add(DRIP, 100, x, y, z);
		if (i >= 0) {
			swarm.size(i, 0.02F, 0.05F);
			swarm.mode[i] = Swarm.STREAK;
			swarm.sprite[i] = Sprite.STREAK;
			swarm.color[i] = Paint.rain();
			Ground.look(swarm, i);
		}
	}

	private static final Mote DRIP = (swarm, i) -> {
		swarm.speedY[i] = Math.max(-1.1F, swarm.speedY[i] - 0.05F);
		swarm.height[i] = 0.05F + 0.14F * -swarm.speedY[i];
		swarm.alpha[i] = Math.min(0.85F, swarm.age[i] / 3F);
		swarm.move(i);
		if (Ground.hits(swarm, i)) {
			Motes.splash(swarm.x[i], Ground.top + 0.01, swarm.z[i], 0.09F, swarm.color[i], 0.8F, 7);
			return false;
		}
		if (swarm.medium[i] == Ground.WATER && Ground.isInFluid(swarm.x[i], swarm.y[i], swarm.z[i])) {
			Motes.ring(swarm.x[i], Ground.top, swarm.z[i], 0.2F, 0.6F, 12);
			return false;
		}
		return true;
	};
}
