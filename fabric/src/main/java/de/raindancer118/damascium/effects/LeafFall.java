package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Leaves and petals come off their tree, sway down with the wind and lie on the ground or swim for a while. */
final class LeafFall implements Source, Mote {
	private static final int FALLING = 0;
	private static final int LYING = 1;
	private static final int SWIMMING = 2;
	/** In ticks. Whatever falls longer than that has been carried off. */
	private static final int LONGEST_FALL = 700;
	private static final int FADE = 40;
	/** So often a leaf looks whether the ground is still there. */
	private static final int CHECK = 16;
	/** Lying on its face, in turns. */
	private static final float FLAT = 0.25F;

	/** Which leaves a tree has. */
	private enum Shape {
		BROAD(Sprite.BROAD, 0.125F, 0.05F, 1), NEEDLE(Sprite.NEEDLES, 0.105F, 0.075F, 0.6F), PETAL(Sprite.PETALS, 0.1F, 0.034F, 3),
		SLIM(Sprite.SLIM, 0.135F, 0.055F, 1);

		final long[] sprites;
		final float size;
		/** Blocks per tick. */
		final float fall;
		final float often;

		Shape(long[] sprites, float size, float fall, float often) {
			this.sprites = sprites;
			this.size = size;
			this.fall = fall;
			this.often = often;
		}

		/** Trees of mods are told apart by their names. */
		static Shape of(Block block) {
			var name = BuiltInRegistries.BLOCK.getKey(block).getPath();
			if (block == Blocks.FLOWERING_AZALEA_LEAVES || name.matches(".*(cherry|blossom|sakura|flower|petal|wisteria).*")) {
				return PETAL;
			}
			if (name.matches(".*(spruce|pine|fir|larch|needle|cedar|cypress|redwood|yew).*")) {
				return NEEDLE;
			}
			return name.matches(".*(mangrove|acacia|willow|jungle|palm|bamboo|eucalyptus|olive).*") ? SLIM : BROAD;
		}
	}

	private final Map<Block, Shape> shapes = new IdentityHashMap<>();

	@Override
	public boolean isOn(Settings settings) {
		return settings.fallingLeaves > 0;
	}

	@Override
	public int sites() {
		return Site.LEAVES.bit;
	}

	@Override
	public void tick(Here here) {
		int leaves = here.count(Site.LEAVES);
		// A whole forest would be too much of a good thing
		float often = leaves / (leaves + 1500F) * here.settings.fallingLeaves / 100 * (0.7F + Wind.at(here.x, here.z));
		here.at(Site.LEAVES, 2.2F * often, this::drop);
	}

	private void drop(Here here, BlockPos.MutableBlockPos pos) {
		var state = here.level.getBlockState(pos);
		if (!Site.LEAVES.mayBe(state)) {
			return;
		}
		var shape = shapes.computeIfAbsent(state.getBlock(), Shape::of);
		if (shape.often < 1 && !Chance.happens(shape.often)) {
			return;
		}
		int color = Paint.tint(state, here.level, pos);
		var shades = Paint.shades(Paint.sprite(state));
		for (int times = Math.max(1, Chance.times(shape.often)); times > 0; times--) {
			double x = pos.getX() + Chance.share();
			double y = pos.getY() - 0.05;
			double z = pos.getZ() + Chance.share();
			if (!Ground.isBlocked(x, y, z)) {
				add(shape, x, y, z, Paint.multiply(color, shades[shades.length / 2 + Chance.below(shades.length / 2)]));
			}
		}
	}

	private void add(Shape shape, double x, double y, double z, int color) {
		var swarm = Effects.SOLID;
		int i = swarm.add(this, LONGEST_FALL, x, y, z);
		if (i < 0) {
			return;
		}
		float size = shape.size * Chance.between(0.8F, 1.2F);
		swarm.size(i, size, size);
		swarm.sprite[i] = Sprite.any(shape.sprites);
		swarm.color[i] = Paint.mix(color, Chance.happens(0.5F) ? 0xFFFFFF : 0x000000, 0.1F * Chance.share());
		swarm.mode[i] = Swarm.TURNED;
		swarm.turn(i, Chance.share(), FLAT, Chance.share());
		swarm.a[i] = Chance.share();
		swarm.b[i] = shape.fall * Chance.between(0.8F, 1.25F);
		Ground.look(swarm, i);
	}

	@Override
	public boolean tick(Swarm swarm, int i) {
		return switch (swarm.state[i]) {
			case FALLING -> fall(swarm, i);
			case LYING -> lie(swarm, i);
			default -> swim(swarm, i);
		};
	}

	private boolean fall(Swarm swarm, int i) {
		swarm.fade(i, 1, 8, FADE);
		float wind = Wind.at(swarm.x[i], swarm.z[i]) * (swarm.light[i] >> 8) / 15;
		// Sways from one side to the other, slowest at the ends
		swarm.a[i] += 0.022F + 0.012F * wind;
		float swing = wave(swarm.a[i]);
		float side = wave(swarm.a[i] * 0.5F + 0.25F);
		swarm.speedX[i] += (Wind.x() * wind * 0.11F + Wind.z() * swing * 0.035F + side * 0.012F - swarm.speedX[i]) * 0.16F;
		swarm.speedZ[i] += (Wind.z() * wind * 0.11F - Wind.x() * swing * 0.035F + side * 0.012F - swarm.speedZ[i]) * 0.16F;
		swarm.speedY[i] += (-swarm.b[i] * (0.55F + 0.9F * Math.abs(swing)) - swarm.speedY[i]) * 0.2F;
		swarm.pitch[i] = FLAT + 0.14F * wave(swarm.a[i] + 0.25F);
		swarm.yaw[i] += 0.004F + 0.01F * wind;
		swarm.roll[i] += 0.006F * swing;
		swarm.move(i);
		if (Ground.hits(swarm, i)) {
			if (swarm.oldY[i] < Ground.top - 0.01) {
				// Against a wall
				swarm.x[i] = swarm.oldX[i];
				swarm.z[i] = swarm.oldZ[i];
				swarm.speedX[i] = swarm.speedZ[i] = 0;
				Ground.look(swarm, i);
				return !Ground.hits(swarm, i) || swarm.age[i] > 1;
			}
			settle(swarm, i, LYING);
		} else if (swarm.medium[i] == Ground.WATER && Ground.isInFluid(swarm.x[i], swarm.y[i], swarm.z[i])) {
			settle(swarm, i, SWIMMING);
		} else if (swarm.medium[i] == Ground.LAVA) {
			return false;
		}
		return true;
	}

	private static void settle(Swarm swarm, int i, int state) {
		int rest = Settings.get().leafRest * 20;
		// Never at the same height, or two leaves flicker where they lie on each other
		swarm.y[i] = Ground.top + 0.008 + 0.02 * Chance.share();
		Ground.look(swarm, i);
		swarm.speed(i, 0, 0, 0);
		swarm.state[i] = state;
		swarm.age[i] = 0;
		swarm.life[i] = FADE + (int) (rest * Chance.between(0.6F, 1.4F));
	}

	private boolean lie(Swarm swarm, int i) {
		rest(swarm, i);
		if ((swarm.age[i] + i) % CHECK != 0) {
			return true;
		}
		if (Ground.lookAgain(swarm, i) == Ground.FULL) {
			return false;
		}
		float wind = Wind.at(swarm.x[i], swarm.z[i]) * (swarm.light[i] >> 8) / 15;
		boolean isLifted = wind > 1 && Chance.happens(0.25F);
		if (isLifted || !Ground.isBlocked(swarm.x[i], swarm.y[i] - 0.06, swarm.z[i])) {
			swarm.state[i] = FALLING;
			swarm.speedY[i] = isLifted ? 0.12F : 0;
			// Is already there, so it does not fade in once more
			swarm.age[i] = 8;
			swarm.life[i] = LONGEST_FALL;
		}
		return true;
	}

	private boolean swim(Swarm swarm, int i) {
		rest(swarm, i);
		float wind = Wind.at(swarm.x[i], swarm.z[i]) * (swarm.light[i] >> 8) / 15;
		swarm.speedX[i] += (Wind.x() * wind * 0.012F - swarm.speedX[i]) * 0.05F;
		swarm.speedZ[i] += (Wind.z() * wind * 0.012F - swarm.speedZ[i]) * 0.05F;
		swarm.move(i);
		swarm.yaw[i] += 0.0008F;
		if ((swarm.age[i] + i) % CHECK == 0 && !Ground.isInFluid(swarm.x[i], swarm.y[i] - 0.06, swarm.z[i])) {
			// At the bank, or the water is gone
			swarm.life[i] = Math.min(swarm.life[i], swarm.age[i] + FADE);
			swarm.speed(i, 0, 0, 0);
		}
		return true;
	}

	private static void rest(Swarm swarm, int i) {
		swarm.alpha[i] = Math.min(1, (float) (swarm.life[i] - swarm.age[i]) / FADE);
		swarm.pitch[i] += (FLAT - swarm.pitch[i]) * 0.5F;
	}

	/** Like a sine from 0 to 1 instead of a whole circle. */
	static float wave(float turns) {
		return net.minecraft.util.Mth.sin(turns * net.minecraft.util.Mth.TWO_PI);
	}
}
