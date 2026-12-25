package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;

/** What flies after sunset: fireflies over the grass, and moths around lights. */
final class NightLife {
	private static final int[] GLOWING = {0x66FFD9, 0x5CF5EE, 0x7DFFB8};
	private static final int[] MOTHS = {0xB4C4CF, 0x8AA0B0, 0xC8D4DC};

	private NightLife() {}

	/** They light up one after the other, for a moment each. */
	static final class Fireflies implements Source, Mote {
		private static final float PULSE = 0.017F;

		@Override
		public boolean isOn(Settings settings) {
			return settings.fireflies > 0;
		}

		@Override
		public int sites() {
			return Site.GRASS.bit;
		}

		@Override
		public void tick(Here here) {
			if (here.night < 0.4F || here.rain > 0.2F) {
				return;
			}
			int count = here.count(Site.GRASS);
			here.at(Site.GRASS, 0.55F * here.night * count / (count + 250F) * here.settings.fireflies / 100, this::appear);
		}

		private void appear(Here here, BlockPos.MutableBlockPos pos) {
			var biome = here.level.getBiome(pos);
			// It is too cold for them, or too dry
			float warmth = biome.value().getBaseTemperature();
			boolean isWet = biome.is(BiomeTags.HAS_SWAMP_HUT) || biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_RIVER);
			if (warmth < 0.45F || !biome.value().hasPrecipitation() || !isWet && !Chance.happens(0.6F)) {
				return;
			}
			var swarm = Effects.SOFT;
			int i = swarm.add(this, 160 + Chance.below(200), pos.getX() + Chance.share(), pos.getY() + Chance.between(0.4F, 1.6F),
					pos.getZ() + Chance.share());
			if (i < 0) {
				return;
			}
			swarm.sprite[i] = Sprite.GLOW;
			swarm.color[i] = GLOWING[Chance.below(GLOWING.length)];
			swarm.glows[i] = true;
			swarm.size(i, 0.14F, 0.14F);
			swarm.a[i] = Chance.share();
			swarm.b[i] = (float) swarm.y[i];
			if (Ground.look(swarm, i) != Ground.FREE) {
				swarm.life[i] = 0;
			}
		}

		@Override
		public boolean tick(Swarm swarm, int i) {
			swarm.a[i] += PULSE;
			float pulse = Math.max(0, LeafFall.wave(swarm.a[i]));
			swarm.fade(i, 1, 20, 20);
			swarm.alpha[i] *= pulse * pulse * 0.95F;
			swarm.speedX[i] = (swarm.speedX[i] + Chance.around(0.006F)) * 0.96F;
			swarm.speedZ[i] = (swarm.speedZ[i] + Chance.around(0.006F)) * 0.96F;
			// Stays about as high as it began
			swarm.speedY[i] = (swarm.speedY[i] + Chance.around(0.004F) + (float) (swarm.b[i] - swarm.y[i]) * 0.0015F) * 0.95F;
			swarm.move(i);
			turnBack(swarm, i);
			return true;
		}
	}

	/** They circle around the light, closer and farther. */
	static final class Moths implements Source, Mote {
		@Override
		public boolean isOn(Settings settings) {
			return settings.moths;
		}

		@Override
		public int sites() {
			return Site.LIGHT.bit;
		}

		@Override
		public void tick(Here here) {
			if (here.night < 0.5F || here.rain > 0.2F) {
				return;
			}
			here.at(Site.LIGHT, Math.min(0.25F, here.count(Site.LIGHT) * 0.014F) * here.night, this::appear);
		}

		private void appear(Here here, BlockPos.MutableBlockPos pos) {
			var biome = here.level.getBiome(pos).value();
			if (!Site.LIGHT.mayBe(here.level.getBlockState(pos)) || biome.getBaseTemperature() < 0.2F) {
				return;
			}
			float angle = Chance.share() * Mth.TWO_PI;
			var swarm = Effects.SOLID;
			int i = swarm.add(this, 200 + Chance.below(160), pos.getX() + 0.5 + 1.4 * Mth.cos(angle),
					pos.getY() + Chance.between(0.2F, 1.3F),
					pos.getZ() + 0.5 + 1.4 * Mth.sin(angle));
			if (i < 0) {
				return;
			}
			swarm.size(i, 0.075F, 0.075F);
			swarm.color[i] = MOTHS[Chance.below(MOTHS.length)];
			swarm.sprite[i] = Sprite.MOTH[0];
			swarm.a[i] = (float) Math.atan2(pos.getZ() + 0.5 - swarm.z[i], pos.getX() + 0.5 - swarm.x[i]);
			swarm.state[i] = Chance.below(1 << 16);
			if (Ground.look(swarm, i) != Ground.FREE) {
				swarm.life[i] = 0;
			}
		}

		@Override
		public boolean tick(Swarm swarm, int i) {
			swarm.fade(i, 1, 12, 16);
			swarm.sprite[i] = Sprite.MOTH[1 - Math.abs((swarm.age[i] + swarm.state[i]) % 4 - 2) + 1 & 3];
			// The way it goes turns by itself towards the light, and jitters
			swarm.a[i] += 0.11F * ((swarm.state[i] & 1) * 2 - 1) + Chance.around(0.5F);
			swarm.speedX[i] = swarm.speedX[i] * 0.8F + Mth.cos(swarm.a[i]) * 0.014F;
			swarm.speedZ[i] = swarm.speedZ[i] * 0.8F + Mth.sin(swarm.a[i]) * 0.014F;
			swarm.speedY[i] = swarm.speedY[i] * 0.85F + Chance.around(0.014F);
			swarm.move(i);
			if (turnBack(swarm, i)) {
				swarm.a[i] += 0.5F * Mth.PI;
			}
			swarm.roll[i] = 0.06F * LeafFall.wave(swarm.age[i] * 0.05F);
			return true;
		}
	}

	/** @return whether something was in the way, it is where it was before then */
	static boolean turnBack(Swarm swarm, int i) {
		if (Ground.look(swarm, i) == Ground.FREE) {
			return false;
		}
		swarm.x[i] = swarm.oldX[i];
		swarm.y[i] = swarm.oldY[i];
		swarm.z[i] = swarm.oldZ[i];
		swarm.speed(i, -swarm.speedX[i], -swarm.speedY[i], -swarm.speedZ[i]);
		Ground.look(swarm, i);
		return true;
	}
}
