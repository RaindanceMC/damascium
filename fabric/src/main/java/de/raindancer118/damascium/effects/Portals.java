package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Portals draw in motes like small comets, each on a spiral. The closer they get, the faster, longer and brighter they are. */
final class Portals implements Source {
	private static final Direction[] SIDES = Direction.values();
	/** From far away to where it goes in. */
	private static final int[] NETHER = {0xC83C6E, 0xFF64AA, 0xFFD2F0};
	private static final int[] END = {0x96641E, 0xD2C846, 0xF0FFD2};
	/** Set in the state of those that belong to the End. The other bits are the side. */
	private static final int IS_END = 8;
	/** Blocks in front of it that have to be free, so nothing shines into the next room. */
	private static final int MOST_BLOCKS = 2;
	private static final float LEAST_WAY = 0.7F;
	private static final float SWIRL = 0.02F;
	private static final float TURNS = 0.045F;

	private static final Mote DRAWN_IN = (swarm, i) -> {
		pull(swarm, i);
		float progress = swarm.progress(i);
		var colors = (swarm.state[i] & IS_END) == 0 ? NETHER : END;
		swarm.color[i] = progress < 0.5F ? Paint.mix(colors[0], colors[1], 2 * progress)
				: Paint.mix(colors[1], colors[2], 2 * progress - 1);
		swarm.height[i] = 3 * swarm.width[i] + 2.2F * swarm.b[i] * swarm.age[i];
		swarm.fade(i, 0.9F, 8, 2);
		return !Ground.hits(swarm, i);
	};

	@Override
	public boolean isOn(Settings settings) {
		return settings.portalMotes;
	}

	@Override
	public int sites() {
		return Site.PORTAL.bit;
	}

	@Override
	public void tick(Here here) {
		here.at(Site.PORTAL, Math.min(8, 0.3F * here.count(Site.PORTAL)), this::begin);
	}

	private void begin(Here here, BlockPos.MutableBlockPos pos) {
		var state = here.level.getBlockState(pos);
		if (!Site.PORTAL.mayBe(state)) {
			return;
		}
		var side = side(state);
		// Its surface, seen from the middle of the block
		float surface = state.is(Blocks.NETHER_PORTAL) ? 0.13F : state.is(Blocks.END_PORTAL) ? 0.25F : 0.5F;
		double x = pos.getX() + 0.5;
		double y = pos.getY() + 0.5;
		double z = pos.getZ() + 0.5;
		int free = 0;
		while (free < MOST_BLOCKS && Site.isOpen(here.level, pos.move(side))) {
			free++;
		}
		float most = free + 0.4F - surface;
		if (most < LEAST_WAY) {
			return;
		}
		float way = Chance.between(LEAST_WAY, most);
		float out = surface + way;
		int i = add(Effects.SOFT, side, way, 26 + Chance.below(18), x + place(side.getStepX(), out), y + place(side.getStepY(), out),
				z + place(side.getStepZ(), out));
		if (i >= 0) {
			Effects.SOFT.state[i] |= state.is(Blocks.NETHER_PORTAL) ? 0 : IS_END;
			Ground.look(Effects.SOFT, i);
		}
	}

	private static double place(int step, float out) {
		return step == 0 ? Chance.around(0.45F) : step * out;
	}

	/** Where one comes from: in front of a flat portal, or anywhere around a gateway. */
	private static Direction side(BlockState state) {
		if (state.is(Blocks.END_PORTAL)) {
			return Direction.UP;
		}
		if (state.is(Blocks.NETHER_PORTAL)) {
			var across = state.getValue(NetherPortalBlock.AXIS) == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
			return Chance.below(2) == 0 ? across : across.getOpposite();
		}
		return SIDES[Chance.below(SIDES.length)];
	}

	/** @param way how far it is from the portal, which it reaches with its last tick */
	static int add(Swarm swarm, Direction side, float way, int life, double x, double y, double z) {
		int i = swarm.add(DRAWN_IN, life, x, y, z);
		if (i >= 0) {
			float size = Chance.between(0.012F, 0.021F);
			swarm.size(i, size, size);
			swarm.mode[i] = Swarm.STREAK;
			swarm.sprite[i] = Sprite.STREAK;
			swarm.glows[i] = true;
			swarm.state[i] = side.get3DDataValue();
			swarm.a[i] = Chance.share();
			// Grows by this much with each tick, and 1 + 2 + … + life ticks make the way
			swarm.b[i] = 2 * way / (life * (life + 1F));
		}
		return i;
	}

	static void pull(Swarm swarm, int i) {
		var side = SIDES[swarm.state[i] & 7];
		float speed = -swarm.b[i] * swarm.age[i];
		swarm.a[i] += TURNS;
		float one = SWIRL * LeafFall.wave(swarm.a[i]);
		float other = SWIRL * LeafFall.wave(swarm.a[i] + 0.25F);
		var axis = side.getAxis();
		swarm.speed(i, axis == Direction.Axis.X ? side.getStepX() * speed : one,
				axis == Direction.Axis.Y ? side.getStepY() * speed : axis == Direction.Axis.X ? one : other,
				axis == Direction.Axis.Z ? side.getStepZ() * speed : other);
		swarm.move(i);
	}
}
