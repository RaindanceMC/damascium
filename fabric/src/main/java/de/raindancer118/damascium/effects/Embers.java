package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SoulFireBlock;

/** Sparks above fire, and bubbles that burst on lava. */
final class Embers {
	/** From fresh to nearly out, for both kinds of fire. */
	private static final int[] FIRE = {0x9AF0FF, 0x3CB4FF, 0x1E6EF5, 0x1432B4};
	private static final int[] SOUL = {0xFFFFD2, 0xFFF07D, 0xEBC83C, 0xA08C1E};

	private Embers() {}

	static final class Sparks implements Source, Mote {
		@Override
		public boolean isOn(Settings settings) {
			return settings.fireSparks;
		}

		@Override
		public int sites() {
			return Site.FIRE.bit;
		}

		@Override
		public void tick(Here here) {
			here.at(Site.FIRE, Math.min(6, 0.16F * here.count(Site.FIRE)), this::fly);
		}

		private void fly(Here here, BlockPos.MutableBlockPos pos) {
			var state = here.level.getBlockState(pos);
			if (!Site.FIRE.mayBe(state)) {
				return;
			}
			boolean isCampfire = state.getBlock() instanceof CampfireBlock;
			float spread = isCampfire ? 0.22F : 0.4F;
			var swarm = Effects.SOFT;
			int i = swarm.add(this, 24 + Chance.below(34), pos.getX() + 0.5 + Chance.around(spread),
					pos.getY() + Chance.between(0.35F, 0.7F), pos.getZ() + 0.5 + Chance.around(spread));
			if (i < 0) {
				return;
			}
			float size = Chance.between(0.05F, 0.085F);
			swarm.size(i, size, size);
			swarm.speed(i, Chance.around(0.02F), Chance.between(0.04F, 0.09F), Chance.around(0.02F));
			swarm.sprite[i] = Sprite.SPARK;
			swarm.state[i] = state.getBlock() instanceof SoulFireBlock || state.is(Blocks.SOUL_CAMPFIRE) ? 1 : 0;
			swarm.color[i] = (swarm.state[i] == 1 ? SOUL : FIRE)[0];
			swarm.glows[i] = true;
			swarm.a[i] = Chance.share();
			Ground.look(swarm, i);
		}

		@Override
		public boolean tick(Swarm swarm, int i) {
			float progress = swarm.progress(i);
			swarm.color[i] = (swarm.state[i] == 1 ? SOUL : FIRE)[Math.min(3, (int) (progress * 4))];
			swarm.fade(i, 1, 2, 10);
			swarm.a[i] += 0.05F;
			float wind = Wind.at(swarm.x[i], swarm.z[i]) * (swarm.light[i] >> 8) / 15;
			swarm.speedX[i] = swarm.speedX[i] * 0.95F + Wind.x() * wind * 0.004F + LeafFall.wave(swarm.a[i]) * 0.003F;
			swarm.speedZ[i] = swarm.speedZ[i] * 0.95F + Wind.z() * wind * 0.004F + LeafFall.wave(swarm.a[i] + 0.3F) * 0.003F;
			swarm.speedY[i] = swarm.speedY[i] * 0.98F + 0.0006F;
			swarm.move(i);
			return !Ground.hits(swarm, i) && swarm.medium[i] != Ground.WATER;
		}
	}

	static final class LavaBubbles implements Source, Mote {
		@Override
		public boolean isOn(Settings settings) {
			return settings.lavaBubbles;
		}

		@Override
		public int sites() {
			return Site.LAVA.bit;
		}

		@Override
		public void tick(Here here) {
			int count = here.count(Site.LAVA);
			here.at(Site.LAVA, 2.4F * count / (count + 120F), this::rise);
		}

		private void rise(Here here, BlockPos.MutableBlockPos pos) {
			var state = here.level.getBlockState(pos);
			if (!Site.LAVA.mayBe(state)) {
				return;
			}
			float size = Chance.between(0.09F, 0.2F);
			double surface = pos.getY() + state.getFluidState().getHeight(here.level, pos);
			var swarm = Effects.SOLID;
			int i = swarm.add(this, 16 + Chance.below(10), pos.getX() + Chance.between(0.2F, 0.8F), surface + size - 0.012,
					pos.getZ() + Chance.between(0.2F, 0.8F));
			if (i >= 0) {
				swarm.size(i, size, size);
				swarm.mode[i] = Swarm.UPRIGHT;
				swarm.sprite[i] = Sprite.LAVA[0];
				swarm.color[i] = 0x5AC8FF;
				swarm.glows[i] = true;
				swarm.alpha[i] = 1;
				swarm.a[i] = size;
			}
		}

		@Override
		public boolean tick(Swarm swarm, int i) {
			int left = swarm.life[i] - swarm.age[i];
			swarm.sprite[i] = Sprite.LAVA[left < 3 ? 3 : Math.min(2, swarm.age[i] * 3 / (swarm.life[i] - 2))];
			swarm.alpha[i] = 1;
			if (left == 2) {
				for (int times = 2 + Chance.below(3); times > 0; times--) {
					drop(swarm.x[i], swarm.y[i], swarm.z[i], swarm.a[i]);
				}
			}
			return true;
		}

		private static void drop(double x, double y, double z, float size) {
			var swarm = Effects.SOFT;
			int i = swarm.add(DROP, 30, x, y, z);
			if (i >= 0) {
				swarm.size(i, 0.06F, 0.06F);
				swarm.speed(i, Chance.around(0.05F), 0.07F + 0.5F * size * Chance.share(), Chance.around(0.05F));
				swarm.sprite[i] = Sprite.DROP;
				swarm.color[i] = 0x329BFF;
				swarm.glows[i] = true;
				Ground.look(swarm, i);
			}
		}

		private static final Mote DROP = (swarm, i) -> {
			swarm.speedY[i] -= 0.018F;
			swarm.alpha[i] = Math.min(1, (swarm.life[i] - swarm.age[i]) / 6F);
			swarm.move(i);
			return !Ground.hits(swarm, i) && swarm.medium[i] == Ground.FREE;
		};
	}
}
