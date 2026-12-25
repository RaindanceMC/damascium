package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.LeavesBlock;

/** What water does when something meets it: a drop of rain, a cow or a boat. */
public final class Splashes {
	private static final Mote FOAM = (swarm, i) -> {
		swarm.speedX[i] *= 0.93F;
		swarm.speedZ[i] *= 0.93F;
		swarm.move(i);
		swarm.width[i] = swarm.height[i] = swarm.a[i] * (0.6F + 0.7F * swarm.progress(i));
		swarm.fade(i, swarm.b[i], 3, swarm.life[i] * 2 / 3);
		if ((swarm.age[i] & 3) == 0 && !Ground.isInFluid(swarm.x[i], swarm.y[i] - 0.08, swarm.z[i])) {
			return false;
		}
		return true;
	};

	private Splashes() {}

	/**
	 * A drop of rain has come down.
	 *
	 * @return false if the game shows it itself
	 */
	public static boolean rain(ParticleOptions kind, double x, double y, double z) {
		var settings = Settings.get();
		if (!settings.fineSplashes || kind != ParticleTypes.RAIN || !Effects.isRunning()) {
			return false;
		}
		if (!settings.rainSplashes || !settings.anyParticles) {
			return true;
		}
		Ground.level = Effects.HERE.level;
		int color = Paint.rain();
		var state = Ground.state(x, y - 0.05, z);
		if (!state.getFluidState().isEmpty()) {
			Motes.ring(x, y, z, Chance.between(0.12F, 0.22F), 0.42F, 9 + Chance.below(5));
			if (Chance.happens(0.4F)) {
				Motes.droplet(x, y + 0.03, z, 0, 0.12F, 0, 0.05F, color, 0.8F, 0);
			}
		} else if (state.getBlock() instanceof LeavesBlock) {
			// Leaves give way, so the drop only jumps to the side
			for (int i = 0; i < 2; i++) {
				Motes.droplet(x, y + 0.02, z, Chance.around(0.07F), Chance.between(0.05F, 0.11F), Chance.around(0.07F), 0.045F, color, 0.7F,
						0);
			}
		} else {
			Motes.splash(x, y + 0.005, z, Chance.between(0.08F, 0.13F), color, 0.75F, 5 + Chance.below(3));
			if (Chance.happens(0.35F)) {
				Motes.droplet(x, y + 0.03, z, Chance.around(0.05F), Chance.between(0.08F, 0.15F), Chance.around(0.05F), 0.04F, color, 0.8F,
						0);
			}
		}
		return true;
	}

	/** Whether the drops of the game are left out when this falls into water. */
	public static boolean replaces(Entity entity) {
		return entity.level().isClientSide && Settings.get().waterCrowns && Settings.get().anyParticles && Effects.isRunning();
	}

	/** Something has fallen into water. */
	public static void fallsIn(Entity entity) {
		if (!replaces(entity) || !Effects.HERE.isInReach(entity.getX(), entity.getY(), entity.getZ())) {
			return;
		}
		Ground.level = Effects.HERE.level;
		double x = entity.getX();
		double z = entity.getZ();
		if (!findSurface(x, entity.getY(), z)) {
			return;
		}
		double surface = Ground.top;
		var speed = entity.getDeltaMovement();
		float width = entity.getBbWidth();
		// A step into the shallows makes a few drops, a jump from a cliff a crown
		float force = Math.clamp((float) (Math.abs(speed.y) * 1.3 + speed.horizontalDistance() * 0.4), 0.12F, 1.3F);
		int color = Motes.spray(Effects.HERE, entity.blockPosition());
		int drops = (int) ((8 + 34 * force * (0.4F + width)) * Math.min(1, Effects.HERE.amount));
		for (int i = 0; i < drops; i++) {
			float angle = (i + Chance.share()) * Mth.TWO_PI / drops;
			float out = Chance.between(0.35F, 1) * (0.05F + 0.09F * force);
			float radius = 0.5F * width + 0.05F;
			Motes.droplet(x + Mth.cos(angle) * radius, surface + 0.02, z + Mth.sin(angle) * radius, Mth.cos(angle) * out,
					Chance.between(0.5F, 1) * (0.12F + 0.36F * force), Mth.sin(angle) * out, Chance.between(0.05F, 0.1F), color, 0.9F,
					0.14F);
		}
		for (int i = 0; i < 1 + (int) (2 * force + 0.6F); i++) {
			Motes.wave(x, surface, z, (0.7F + width) * (0.8F + force) * (1 - 0.18F * i), 0.75F - 0.15F * i, 22 + (int) (14 * force), 5 * i);
		}
		for (int i = 0; i < 4 * width * (1 + force); i++) {
			float angle = Chance.share() * Mth.TWO_PI;
			foam(x + Mth.cos(angle) * width * 0.6, surface, z + Mth.sin(angle) * width * 0.6, Mth.cos(angle) * 0.03F,
					Mth.sin(angle) * 0.03F,
					Chance.between(0.12F, 0.22F), 0.7F, 24 + Chance.below(16));
		}
	}

	/** Looks for the end of the water a bit up and down. */
	private static boolean findSurface(double x, double y, double z) {
		for (int step = 1; step >= -1; step--) {
			if (Ground.isInFluid(x, Math.floor(y) + step + 0.01, z)) {
				return true;
			}
		}
		return false;
	}

	/** In every tick of a boat. */
	public static void sails(Boat boat) {
		if (!boat.level().isClientSide || !Settings.get().boatWaves || !Settings.get().anyParticles || !Effects.isRunning()) {
			return;
		}
		double stepX = boat.getX() - boat.xo;
		double stepZ = boat.getZ() - boat.zo;
		float speed = (float) Math.sqrt(stepX * stepX + stepZ * stepZ);
		if (speed < 0.07F || speed > 3 || !Effects.HERE.isInReach(boat.getX(), boat.getY(), boat.getZ())) {
			return;
		}
		Ground.level = Effects.HERE.level;
		if (!findSurface(boat.getX(), boat.getY(), boat.getZ())) {
			return;
		}
		double surface = Ground.top;
		float aheadX = (float) stepX / speed;
		float aheadZ = (float) stepZ / speed;
		float force = Math.min(1, speed / 0.4F);
		int color = Motes.spray(Effects.HERE, boat.blockPosition());
		for (int side = -1; side <= 1; side += 2) {
			// Foam goes to the sides from the bow on, and stays behind as the wake
			for (int times = Chance.times((0.6F + 1.6F * force) * Math.min(1, Effects.HERE.amount)); times > 0; times--) {
				float along = Chance.between(-0.3F, 0.95F);
				float across = side * (0.72F + 0.12F * (0.95F - along));
				float out = side * (0.02F + 0.05F * force) * Chance.between(0.7F, 1.3F);
				foam(boat.getX() + aheadX * along - aheadZ * across, surface, boat.getZ() + aheadZ * along + aheadX * across,
						-aheadZ * out + aheadX * speed * 0.15F, aheadX * out + aheadZ * speed * 0.15F, Chance.between(0.12F, 0.24F),
						0.35F + 0.4F * force, 26 + Chance.below(22));
			}
			if (Chance.happens(force * 0.9F * Math.min(1, Effects.HERE.amount))) {
				float out = side * Chance.between(0.05F, 0.12F) * force;
				Motes.droplet(boat.getX() + aheadX * 0.9 - aheadZ * side * 0.6, surface + 0.05,
						boat.getZ() + aheadZ * 0.9 + aheadX * side * 0.6,
						-aheadZ * out + aheadX * speed * 0.7F, Chance.between(0.08F, 0.2F) * force, aheadX * out + aheadZ * speed * 0.7F,
						Chance.between(0.04F, 0.08F), color, 0.85F, 0.1F);
			}
		}
	}

	static void foam(double x, double surface, double z, float speedX, float speedZ, float size, float alpha, int life) {
		int i = Motes.lying(FOAM, life, x, surface, z, size * 0.6F);
		if (i >= 0) {
			var swarm = Effects.SOFT;
			swarm.speed(i, speedX, 0, speedZ);
			swarm.sprite[i] = Sprite.any(Sprite.FOAM);
			swarm.a[i] = size;
			swarm.b[i] = alpha;
		}
	}
}
