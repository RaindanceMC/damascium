package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.core.BlockPos;

/** What hangs in the air: pollen over flowers, dust in caves, and sand that the wind takes along. */
final class AirMotes {
	private AirMotes() {}

	/** Drifts with the air and is gone some time. */
	private static final Mote FLOATS = (swarm, i) -> {
		float wind = Wind.at(swarm.x[i], swarm.z[i]) * (swarm.light[i] >> 8) / 15;
		swarm.speedX[i] += (Wind.x() * wind * 0.045F - swarm.speedX[i]) * 0.05F + Chance.around(0.0012F);
		swarm.speedZ[i] += (Wind.z() * wind * 0.045F - swarm.speedZ[i]) * 0.05F + Chance.around(0.0012F);
		swarm.speedY[i] = swarm.speedY[i] * 0.97F + Chance.around(0.0012F) + swarm.b[i];
		swarm.fade(i, swarm.a[i], 30, 30);
		swarm.move(i);
		NightLife.turnBack(swarm, i);
		return true;
	};

	static final class Pollen implements Source {
		private static final int[] COLORS = {0x9CF2FF, 0xC4FAFF, 0xF4FFFF};

		@Override
		public boolean isOn(Settings settings) {
			return settings.pollen;
		}

		@Override
		public int sites() {
			return Site.FLOWER.bit;
		}

		@Override
		public void tick(Here here) {
			if (here.night > 0.2F || here.rain > 0.1F) {
				return;
			}
			int count = here.count(Site.FLOWER);
			here.at(Site.FLOWER, 1.4F * count / (count + 60F), this::rise);
		}

		private void rise(Here here, BlockPos.MutableBlockPos pos) {
			var swarm = Effects.SOFT;
			int i = swarm.add(FLOATS, 140 + Chance.below(140), pos.getX() + Chance.share(), pos.getY() + Chance.between(0.4F, 0.9F),
					pos.getZ() + Chance.share());
			if (i < 0) {
				return;
			}
			float size = Chance.between(0.055F, 0.1F);
			swarm.size(i, size, size);
			swarm.sprite[i] = Sprite.MOTE;
			swarm.color[i] = COLORS[Chance.below(COLORS.length)];
			swarm.a[i] = Chance.between(0.45F, 0.8F);
			swarm.b[i] = 0.0005F;
			Ground.look(swarm, i);
		}
	}

	/** Only deep below, where the light of a torch meets nothing but still air. */
	static final class CaveDust implements Source {
		private static final float REACH = 9;

		@Override
		public boolean isOn(Settings settings) {
			return settings.caveDust;
		}

		@Override
		public void tick(Here here) {
			if (!here.isInCave) {
				return;
			}
			for (int times = Chance.times(0.8F * here.amount); times > 0; times--) {
				var swarm = Effects.SOFT;
				int i = swarm.add(FLOATS, 100 + Chance.below(120), here.x + Chance.around(REACH), here.y + Chance.around(4.5F),
						here.z + Chance.around(REACH));
				if (i < 0) {
					return;
				}
				float size = Chance.between(0.035F, 0.07F);
				swarm.size(i, size, size);
				swarm.sprite[i] = Sprite.MOTE;
				swarm.color[i] = 0xC8D6E0;
				swarm.a[i] = Chance.between(0.25F, 0.5F);
				swarm.b[i] = -0.0002F;
				// In the open there is no dust, and in the dark nobody sees it
				if (Ground.look(swarm, i) != Ground.FREE || swarm.light[i] >> 8 > 0 || (swarm.light[i] & 15) < 2) {
					swarm.remove(i);
				}
			}
		}
	}

	/** Grains and thin veils close to the ground, in deserts and badlands. */
	static final class Sand implements Source {
		private static final Mote GRAIN = (swarm, i) -> {
			swarm.fade(i, swarm.a[i], 4, 10);
			swarm.speedY[i] = swarm.speedY[i] * 0.9F + Chance.around(0.012F);
			swarm.move(i);
			return !Ground.hits(swarm, i);
		};
		private static final Mote VEIL = (swarm, i) -> {
			swarm.fade(i, swarm.a[i], 14, 22);
			swarm.width[i] += 0.006F;
			swarm.height[i] += 0.0016F;
			swarm.move(i);
			return !Ground.hits(swarm, i) || swarm.alpha[i] < 0.03F;
		};

		@Override
		public boolean isOn(Settings settings) {
			return settings.driftingSand;
		}

		@Override
		public int sites() {
			return Site.SAND.bit;
		}

		@Override
		public void tick(Here here) {
			int count = here.count(Site.SAND);
			here.at(Site.SAND, 40F * count / (count + 1200F), this::blow);
		}

		private void blow(Here here, BlockPos.MutableBlockPos pos) {
			float wind = Wind.at(pos.getX(), pos.getZ());
			// Beaches are wet
			if (!Chance.happens(0.12F + wind * wind * 4) || here.level.getBiome(pos).value().hasPrecipitation()) {
				return;
			}
			var state = here.level.getBlockState(pos);
			if (!Site.SAND.mayBe(state)) {
				return;
			}
			var shades = Paint.shades(Paint.sprite(state));
			double x = pos.getX() + Chance.share();
			double z = pos.getZ() + Chance.share();
			boolean isVeil = Chance.happens(0.25F);
			var swarm = Effects.SOFT;
			int i = swarm.add(isVeil ? VEIL : GRAIN, isVeil ? 44 + Chance.below(16) : 18 + Chance.below(16), x,
					pos.getY() + 1 + (isVeil ? 0.25 : Chance.between(0.04F, 0.35F)), z);
			if (i < 0) {
				return;
			}
			float speed = wind * Chance.between(0.22F, 0.36F);
			swarm.speed(i, Wind.x() * speed, 0.004F, Wind.z() * speed);
			// A bit lighter, or nobody sees it over the same sand
			swarm.color[i] = Paint.mix(shades[Paint.SHADES / 2 + Chance.below(Paint.SHADES / 2)], 0xFFFFFF, isVeil ? 0.15F : 0.3F);
			if (isVeil) {
				swarm.mode[i] = Swarm.UPRIGHT;
				swarm.sprite[i] = Sprite.any(Sprite.CLOUD);
				swarm.size(i, Chance.between(0.7F, 1.3F), Chance.between(0.2F, 0.35F));
				swarm.a[i] = Chance.between(0.16F, 0.28F);
			} else {
				swarm.mode[i] = Swarm.STREAK;
				swarm.sprite[i] = Sprite.STREAK;
				swarm.size(i, 0.02F, Chance.between(0.12F, 0.3F));
				swarm.a[i] = 0.9F;
			}
			Ground.look(swarm, i);
		}
	}
}
