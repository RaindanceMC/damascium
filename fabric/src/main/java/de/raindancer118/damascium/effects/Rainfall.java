package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.util.Mth;

/**
 * Rain that comes in gusts and falls slanted, in place of the straight curtains of the game. Shader packs keep theirs, because many of them
 * already move it.
 */
final class Rainfall implements Source, Mote {
	/** In blocks, as far as the game shows rain with fancy graphics. */
	private static final int REACH = 12;
	private static final int ABOVE = 11;
	private static final float SPEED = 1.15F;
	private static final float PER_TICK = 170;

	/** Whether the game leaves its own rain out. */
	static boolean replacesCurtains() {
		var settings = Settings.get();
		return settings.gustyRain && settings.rain && settings.anyParticles && !Shading.isOn();
	}

	@Override
	public boolean isOn(Settings settings) {
		return settings.gustyRain;
	}

	@Override
	public void tick(Here here) {
		if (here.rain <= 0 || !replacesCurtains()) {
			return;
		}
		int color = Paint.rain();
		// The setting for how much there is of everything does not count here, or it would rain less than it does
		float often = PER_TICK * here.rain * here.rain * Math.max(0.5F, Math.min(1, here.amount));
		for (int times = Chance.times(often * 1.6F); times > 0; times--) {
			drop(here, color);
		}
	}

	private void drop(Here here, int color) {
		// More of them close to the camera, where they are large
		float far = REACH * (float) Math.sqrt(Chance.share());
		float angle = Chance.share() * Mth.TWO_PI;
		double x = here.x + far * Mth.cos(angle);
		double z = here.z + far * Mth.sin(angle);
		float wind = Wind.at(x, z);
		// Whole sheets of rain go past with the wind
		if (!Chance.happens(0.3F + 0.75F * wind / Wind.force())) {
			return;
		}
		double y = here.y + ABOVE - Chance.share() * SPEED;
		int blockX = Mth.floor(x);
		int blockZ = Mth.floor(z);
		int ground = here.roofs.height(blockX, blockZ);
		if (y < ground || ground < here.y - 24 || !here.roofs.rains(blockX, blockZ)) {
			return;
		}
		var swarm = Effects.SOFT;
		int i = swarm.add(this, 40, x, y, z);
		if (i < 0) {
			return;
		}
		float speed = SPEED * Chance.between(0.9F, 1.15F);
		swarm.speed(i, Wind.x() * wind * 0.34F, -speed, Wind.z() * wind * 0.34F);
		swarm.mode[i] = Swarm.STREAK;
		swarm.size(i, 0.014F, Chance.between(0.22F, 0.42F));
		swarm.sprite[i] = Sprite.STREAK;
		swarm.color[i] = color;
		swarm.a[i] = Chance.between(0.35F, 0.65F);
		swarm.light[i] = here.roofs.light(blockX, blockZ);
	}

	@Override
	public boolean tick(Swarm swarm, int i) {
		swarm.alpha[i] = swarm.a[i] * Math.min(1, swarm.age[i] / 3F);
		swarm.move(i);
		return swarm.y[i] + 0.3 > Effects.HERE.roofs.height(Mth.floor(swarm.x[i]), Mth.floor(swarm.z[i]));
	}
}
