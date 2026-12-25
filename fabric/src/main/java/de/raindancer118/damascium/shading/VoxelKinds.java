package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.mixin.SpriteContentsAccessor;
import java.util.Arrays;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** What a block is for light that moves through a {@link VoxelVolume}, as a number of 16 bits. */
final class VoxelKinds {
	static final int AIR = 0;
	static final int WALL = 1;
	/** Stairs, fences and everything else that fills only a part of its place. */
	static final int PART = 2;
	static final int CLEAR = 3;
	static final int WATER = 4;
	static final int LEAVES = 5;
	/** From here on the numbers are those of the pack, with half of the light that the block gives in the three bits above. */
	static final int NAMED = 100;
	private static final int MOST_NAMES = 1 << 12;
	/** With this bit the rest is a color, 5 bits each for red, green and blue. */
	static final int LIGHT = 0x8000;
	// What our pack calls them
	private static final int LEAVES_NAME = 3;
	private static final int WATER_NAME = 5;
	private static final int GLASS_NAME = 6;
	private static final int BRIGHTEST = 15;
	private static final short UNKNOWN = (short) 0x7FFF;

	private final PackIds names;
	private final short[] known;

	VoxelKinds(PackIds names) {
		this.names = names;
		known = new short[Block.BLOCK_STATE_REGISTRY.size()];
		Arrays.fill(known, UNKNOWN);
	}

	/** Remembered, because sections ask 4096 times each. */
	short of(BlockState state) {
		int id = Block.BLOCK_STATE_REGISTRY.getId(state);
		if (id < 0 || id >= known.length) {
			return AIR;
		}
		if (known[id] == UNKNOWN) {
			known[id] = (short) kind(state, names.block(state), VoxelKinds::average);
		}
		return known[id];
	}

	/**
	 * @param name the number that the pack gives to it
	 * @param color of its texture, as 0xRRGGBB
	 */
	static int kind(BlockState state, int name, ToIntFunction<BlockState> color) {
		int light = state.getLightEmission();
		boolean isGlass = name % NAMED == GLASS_NAME;
		if (name >= NAMED && name < MOST_NAMES && (light > 0 || isGlass)) {
			return name | light / 2 * MOST_NAMES;
		}
		if (light > 0) {
			return LIGHT | dimmed(color.applyAsInt(state), light);
		}
		if (state.isAir()) {
			return AIR;
		}
		if (state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
			return WALL;
		}
		return switch (name) {
			case LEAVES_NAME -> LEAVES;
			case WATER_NAME -> WATER;
			case GLASS_NAME -> CLEAR;
			default -> state.canOcclude() ? PART : AIR;
		};
	}

	/** The strongest of the three is as bright as the light. */
	private static int dimmed(int color, int emission) {
		int red = color >> 16 & 255;
		int green = color >> 8 & 255;
		int blue = color & 255;
		float most = Math.max(Math.max(red, green), Math.max(blue, 1));
		float scale = 31F * emission / BRIGHTEST / most;
		return Math.round(red * scale) << 10 | Math.round(green * scale) << 5 | Math.round(blue * scale);
	}

	/** Of a texture mostly the bright parts shine. */
	private static int average(BlockState state) {
		var sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state).contents();
		NativeImage image = ((SpriteContentsAccessor) sprite).damascium$image();
		double red = 0;
		double green = 0;
		double blue = 0;
		double sum = 1e-3;
		for (int y = 0; y < sprite.height(); y++) {
			for (int x = 0; x < sprite.width(); x++) {
				int pixel = image.getPixelRGBA(x, y);
				double r = pixel & 255;
				double g = pixel >> 8 & 255;
				double b = pixel >> 16 & 255;
				double weight = Math.pow(Math.max(r, Math.max(g, b)) / 255, 4) * (pixel >>> 24);
				red += r * weight;
				green += g * weight;
				blue += b * weight;
				sum += weight;
			}
		}
		return (int) (red / sum) << 16 | (int) (green / sum) << 8 | (int) (blue / sum);
	}
}
