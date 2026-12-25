package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Foam, spray and mist where falling water ends. */
final class Waterfalls implements Source {
	private static final int HIGHEST = 8;

	private static final Mote MIST = (swarm, i) -> {
		float wind = Wind.at(swarm.x[i], swarm.z[i]) * (swarm.light[i] >> 8) / 15;
		swarm.speedX[i] = swarm.speedX[i] * 0.95F + Wind.x() * wind * 0.0016F;
		swarm.speedZ[i] = swarm.speedZ[i] * 0.95F + Wind.z() * wind * 0.0016F;
		swarm.speedY[i] *= 0.96F;
		swarm.move(i);
		swarm.width[i] = swarm.height[i] = swarm.b[i] * (0.5F + 0.8F * swarm.progress(i));
		swarm.fade(i, swarm.a[i], 10, 26);
		if (Ground.hits(swarm, i)) {
			swarm.x[i] = swarm.oldX[i];
			swarm.y[i] = swarm.oldY[i];
			swarm.z[i] = swarm.oldZ[i];
			swarm.speed(i, 0, 0, 0);
			Ground.look(swarm, i);
		}
		return true;
	};

	@Override
	public boolean isOn(Settings settings) {
		return settings.waterfallMist;
	}

	@Override
	public int sites() {
		return Site.WATERFALL.bit;
	}

	@Override
	public void tick(Here here) {
		here.at(Site.WATERFALL, Math.min(24, 1.3F * here.count(Site.WATERFALL)), this::end);
	}

	private void end(Here here, BlockPos.MutableBlockPos pos) {
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		int height = 0;
		while (height < HIGHEST && Site.isFalling(here.level.getBlockState(pos))) {
			height++;
			pos.move(0, 1, 0);
		}
		pos.set(x, y, z);
		if (height < 1) {
			return;
		}
		float force = (float) (height + 1) / (HIGHEST + 1);
		float angle = Chance.share() * Mth.TWO_PI;
		float outX = Mth.cos(angle);
		float outZ = Mth.sin(angle);
		// From the middle to the edge of the block and a bit further, whatever the direction
		float edge = 0.52F / Math.max(Math.abs(outX), Math.abs(outZ));
		double atX = x + 0.5 + outX * edge;
		double atZ = z + 0.5 + outZ * edge;
		double atY = y + 0.1;
		if (Ground.isBlocked(atX, atY, atZ) || Site.isFalling(Ground.state(atX, atY, atZ))) {
			return;
		}
		if (Ground.isInFluid(atX, atY, atZ) || Ground.isInFluid(atX, y - 0.2, atZ)) {
			double surface = Ground.top;
			Splashes.foam(atX + outX * 0.1, surface, atZ + outZ * 0.1, outX * Chance.between(0.015F, 0.05F),
					outZ * Chance.between(0.015F, 0.05F),
					Chance.between(0.16F, 0.3F), 0.75F, 24 + Chance.below(20));
			atY = surface + 0.05;
		}
		int color = Motes.spray(here, pos);
		if (Chance.happens(0.25F + 0.5F * force)) {
			float out = Chance.between(0.02F, 0.05F + 0.06F * force);
			Motes.droplet(atX, atY + 0.03, atZ, outX * out, Chance.between(0.06F, 0.1F + 0.16F * force), outZ * out,
					Chance.between(0.04F, 0.08F),
					color, 0.85F, 0.1F);
		}
		if (Chance.happens(0.45F * force)) {
			mist(atX, atY + 0.15, atZ, outX, outZ, force);
		}
	}

	private static void mist(double x, double y, double z, float outX, float outZ, float force) {
		var swarm = Effects.SOFT;
		int i = swarm.add(MIST, 45 + Chance.below(35), x, y, z);
		if (i < 0) {
			return;
		}
		float out = Chance.between(0.01F, 0.03F + 0.02F * force);
		swarm.speed(i, outX * out, Chance.between(0.012F, 0.02F + 0.04F * force), outZ * out);
		swarm.sprite[i] = Sprite.any(Sprite.CLOUD);
		// Never so thick that it hides somebody. Many shader packs leave out what is fainter than a tenth
		swarm.a[i] = Chance.between(0.07F, 0.16F) * (Shading.isOn() ? 1.4F : 1);
		swarm.b[i] = Chance.between(0.35F, 0.55F + 0.5F * force);
		swarm.turn(i, 0, 0, 0.25F * Chance.below(4));
		Ground.look(swarm, i);
	}
}
