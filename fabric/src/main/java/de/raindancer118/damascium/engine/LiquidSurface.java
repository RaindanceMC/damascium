package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;

/**
 * The surface of still liquids away from any shore. Its blocks only differ in light and colour, and those are the same for most of them. So
 * Minecraft draws the first two, and if these are equal all others are copies.
 */
final class LiquidSurface {
	private static final int LAYER = Region.SIZE * Region.SIZE;
	private static final int KNOWN = 64;

	/** How blocks with one light and one colour look. */
	static final class Look {
		private BlockTraits liquid;
		private long light;
		private int color;
		/** As if the block was the first one of its section. Null until one was drawn. */
		int[] quads;
		private long drawnAt;
		/** Drawn in two places, with the same result. */
		boolean sure;
	}

	private final Look[] looks = new Look[KNOWN];
	/** Another mod made its look depend on the place. */
	private BlockTraits odd;

	LiquidSurface() {
		Arrays.setAll(looks, i -> new Look());
	}

	/** @return how the block looks, or null if it is not like its neighbours */
	Look of(Region region, BlockTraits liquid, BlockPos pos, int index) {
		if (!liquid.still || liquid == odd || !isAway(region, liquid, index)) {
			return null;
		}
		long light = (region.cell(index) & Region.LIGHT) << 32 | region.cell(index + LAYER) & Region.LIGHT;
		int color = liquid.state.getFluidState().is(FluidTags.LAVA) ? -1 : region.getBlockTint(pos, BiomeColors.WATER_COLOR_RESOLVER);
		var look = looks[(int) (((light ^ color) + liquid.liquid) * 0x9E3779B97F4A7C15L >>> 58)];
		if (look.liquid != liquid || look.light != light || look.color != color) {
			look.liquid = liquid;
			look.light = light;
			look.color = color;
			look.quads = null;
			look.sure = false;
		}
		return look;
	}

	/** @param drawn what Minecraft made of the block, see {@link MeshSink#recorded} */
	void learn(Look look, BlockPos pos, int[] drawn) {
		if (look.quads == null) {
			look.quads = drawn;
			look.drawnAt = pos.asLong();
		} else if (!Arrays.equals(look.quads, drawn)) {
			odd = look.liquid;
		} else {
			look.sure = look.drawnAt != pos.asLong();
		}
	}

	/** Everything Minecraft looks at: the same around it, air above all of that, and below something that leaves nothing to see. */
	private static boolean isAway(Region region, BlockTraits liquid, int index) {
		if (!HiddenLiquids.closes(liquid.liquid, region.traits(index - LAYER).liquid)) {
			return false;
		}
		for (int row = index - Region.SIZE; row <= index + Region.SIZE; row += Region.SIZE) {
			for (int at = row - 1; at <= row + 1; at++) {
				if (region.traits(at).state != liquid.state || !region.traits(at + LAYER).air) {
					return false;
				}
			}
		}
		return true;
	}
}
