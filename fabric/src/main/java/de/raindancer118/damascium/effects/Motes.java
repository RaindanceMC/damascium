package de.raindancer118.damascium.effects;

import net.minecraft.core.BlockPos;

/** Simple kinds of particles that more than one effect needs. */
final class Motes {
	/** Lying on its face, in turns. */
	static final float FLAT = 0.25F;
	private static final float GRAVITY = 0.045F;
	/** How far above a surface something lies, so that it can be seen. */
	private static final float ABOVE = 0.012F;

	/** A drop that flies until it meets something. */
	private static final Mote DROPLET = (swarm, i) -> {
		swarm.speedY[i] -= GRAVITY;
		swarm.move(i);
		swarm.alpha[i] = swarm.a[i] * Math.min(1, (swarm.life[i] - swarm.age[i]) / 4F);
		if (Ground.hits(swarm, i)) {
			return false;
		}
		if (swarm.medium[i] == Ground.WATER && Ground.isInFluid(swarm.x[i], swarm.y[i], swarm.z[i])) {
			if (swarm.b[i] > 0 && swarm.oldY[i] >= Ground.top - 0.05) {
				ring(swarm.x[i], Ground.top, swarm.z[i], swarm.b[i], 0.5F, 10);
			}
			return false;
		}
		return true;
	};

	/** A circle on water, in the four pictures for it. */
	private static final Mote RING = (swarm, i) -> {
		float progress = swarm.progress(i);
		swarm.sprite[i] = Sprite.RING[Math.min(3, (int) (progress * 4))];
		swarm.alpha[i] = swarm.a[i] * (1 - progress * progress);
		return true;
	};

	/** A larger one that really grows. */
	private static final Mote WAVE = (swarm, i) -> {
		// Negative as long as it has not begun
		if (swarm.state[i] > 0) {
			swarm.state[i]--;
			swarm.age[i] = 0;
			return true;
		}
		float progress = swarm.progress(i);
		float size = swarm.b[i] * (float) Math.sqrt(progress);
		swarm.width[i] = swarm.height[i] = size;
		swarm.alpha[i] = swarm.a[i] * (1 - progress);
		return true;
	};

	/** Goes through its pictures once where it is. */
	private static final Mote SPLASH = (swarm, i) -> {
		swarm.sprite[i] = Sprite.SPLASH[Math.min(3, swarm.age[i] * 4 / (swarm.life[i] + 1))];
		return true;
	};

	private Motes() {}

	/**
	 * @param ring half of the size of the circle it makes on water, or 0
	 * @param alpha at first
	 */
	static void droplet(double x, double y, double z, float speedX, float speedY, float speedZ, float size, int color, float alpha,
			float ring) {
		var swarm = Effects.SOFT;
		int i = swarm.add(DROPLET, 60, x, y, z);
		if (i < 0) {
			return;
		}
		swarm.size(i, size, size);
		swarm.speed(i, speedX, speedY, speedZ);
		swarm.sprite[i] = Sprite.DROP;
		swarm.color[i] = color;
		swarm.a[i] = swarm.alpha[i] = alpha;
		swarm.b[i] = ring;
		Ground.look(swarm, i);
	}

	/** @param size half of it at the end */
	static void ring(double x, double surface, double z, float size, float alpha, int life) {
		int i = lying(RING, life, x, surface, z, size);
		if (i >= 0) {
			Effects.SOFT.a[i] = Effects.SOFT.alpha[i] = alpha;
			Effects.SOFT.sprite[i] = Sprite.RING[0];
		}
	}

	/** @param delay in ticks until it begins */
	static void wave(double x, double surface, double z, float size, float alpha, int life, int delay) {
		int i = lying(WAVE, life, x, surface, z, 0);
		if (i >= 0) {
			var swarm = Effects.SOFT;
			swarm.sprite[i] = Sprite.WAVE;
			swarm.a[i] = alpha;
			swarm.b[i] = size;
			swarm.state[i] = delay;
		}
	}

	static void splash(double x, double y, double z, float size, int color, float alpha, int life) {
		var swarm = Effects.SOFT;
		int i = swarm.add(SPLASH, life, x, y + size, z);
		if (i < 0) {
			return;
		}
		swarm.size(i, size, size);
		swarm.mode[i] = Swarm.UPRIGHT;
		swarm.sprite[i] = Sprite.SPLASH[0];
		swarm.color[i] = color;
		swarm.alpha[i] = swarm.oldAlpha[i] = alpha;
		Ground.look(swarm, i);
	}

	/** @return something flat on a surface that cannot be seen yet, or -1 if there is no room */
	static int lying(Mote kind, int life, double x, double surface, double z, float size) {
		var swarm = Effects.SOFT;
		int i = swarm.add(kind, life, x, surface + ABOVE * (1 + Chance.share()), z);
		if (i >= 0) {
			swarm.size(i, size, size);
			swarm.mode[i] = Swarm.TURNED;
			swarm.turn(i, 0.25F * Chance.below(4), FLAT, 0);
			// At the surface of a full block the point may still belong to the block below
			Ground.look(swarm, i);
			swarm.light[i] = Ground.light(x, surface + 0.2, z);
		}
		return i;
	}

	/** Water that is in the air: its color there, nearly white. */
	static int spray(Here here, BlockPos pos) {
		return Paint.mix(Paint.water(here.level, pos), 0xFFFFFF, 0.65F);
	}
}
