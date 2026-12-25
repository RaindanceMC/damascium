package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ores catch the light now and then. Only a side that the player sees anyway, in light that is bright enough to see it, so nobody finds
 * anything this way.
 */
final class Glints implements Source, Mote {
	private static final double REACH = 14;
	/** Of 15. */
	private static final int BRIGHT = 6;
	private static final int[] STEPS = {0, 1, 2, 2, 1, 0};

	@Override
	public boolean isOn(Settings settings) {
		return settings.oreGlints;
	}

	@Override
	public int sites() {
		return Site.ORE.bit;
	}

	@Override
	public void tick(Here here) {
		here.at(Site.ORE, Math.min(2, 0.03F * here.count(Site.ORE)), this::shine);
	}

	private void shine(Here here, BlockPos.MutableBlockPos pos) {
		var player = Minecraft.getInstance().player;
		var state = here.level.getBlockState(pos);
		if (player == null || here.distance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH
				|| !Site.ORE.mayBe(state)) {
			return;
		}
		var side = Direction.from3DDataValue(Chance.below(6));
		double x = place(pos.getX(), side.getStepX());
		double y = place(pos.getY(), side.getStepY());
		double z = place(pos.getZ(), side.getStepZ());
		boolean isTurnedAway = (here.x - x) * side.getStepX() + (here.y - y) * side.getStepY() + (here.z - z) * side.getStepZ() <= 0;
		int light = Ground.light(x, y, z);
		if (isTurnedAway || Math.max(light & 15, (light >> 8) * (1 - here.night)) < BRIGHT) {
			return;
		}
		var seen = here.level.clip(new ClipContext(new Vec3(here.x, here.y, here.z), new Vec3(x, y, z), ClipContext.Block.VISUAL,
				ClipContext.Fluid.NONE, player));
		if (seen.getType() != HitResult.Type.MISS) {
			return;
		}
		var swarm = Effects.SOFT;
		int i = swarm.add(this, 11, x, y, z);
		if (i >= 0) {
			swarm.size(i, 0.11F, 0.11F);
			swarm.sprite[i] = Sprite.GLINT[0];
			swarm.color[i] = Paint.mix(Paint.brightest(Paint.sprite(state)), 0xFFFFFF, 0.55F);
			swarm.light[i] = light;
		}
	}

	private static double place(int block, int step) {
		return block + 0.5 + (step == 0 ? Chance.around(0.34F) : step * 0.53);
	}

	@Override
	public boolean tick(Swarm swarm, int i) {
		swarm.sprite[i] = Sprite.GLINT[STEPS[swarm.age[i] * STEPS.length / (swarm.life[i] + 1)]];
		swarm.fade(i, 0.95F, 2, 3);
		return true;
	}
}
