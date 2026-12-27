package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.Collection;
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * What each texture of a block belongs to, as a small picture of the atlas. Shaders find out with it what they are drawing, so the terrain
 * does not have to say so and can stay as it is when somebody turns the wind on. The numbers are those in sway.glsl and terrain.vsh.
 */
final class KindMap {
	static final int NOTHING = 0;
	static final int PLANT = 1;
	static final int UPPER_HALF = 2;
	static final int LEAVES = 3;
	static final int WATER = 4;

	/** A larger picture would mean that a texture sits at an odd place. */
	private static final int MOST_CELLS = 1 << 22;

	private KindMap() {}

	/** Where a texture lies in the atlas, in pixels. */
	record Patch(int x, int y, int width, int height, int kind) {}

	/** Only what stands in the ground or hangs in the air. Mushrooms, sea pickles and azaleas are too stiff. */
	static int of(BlockState state) {
		var block = state.getBlock();
		if (block instanceof LeavesBlock || block instanceof VineBlock || block instanceof GrowingPlantBlock
				|| block instanceof SugarCaneBlock) {
			return LEAVES;
		}
		if (!(block instanceof BushBlock) || block instanceof MushroomBlock || block instanceof SeaPickleBlock
				|| block instanceof AzaleaBlock || block instanceof WaterlilyBlock) {
			return NOTHING;
		}
		boolean isUpper = block instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
		return isUpper ? UPPER_HALF : PLANT;
	}

	/** @return how many pixels are one, so that every patch begins and ends with one */
	static int cell(Collection<Patch> patches, int width, int height) {
		int cell = gcd(width, height);
		for (var patch : patches) {
			cell = gcd(gcd(gcd(gcd(cell, patch.x), patch.y), patch.width), patch.height);
		}
		while ((long) (width / cell) * (height / cell) > MOST_CELLS) {
			cell *= 2;
		}
		return cell;
	}

	private static int gcd(int a, int b) {
		return b == 0 ? a : gcd(b, a % b);
	}

	/** What two kinds share stays as it is. */
	static void paint(Collection<Patch> patches, int cell, int rowLength, ByteBuffer pixels) {
		for (int round = 0; round < 2; round++) {
			for (var patch : patches) {
				for (int y = patch.y / cell; y < (patch.y + patch.height) / cell; y++) {
					for (int x = patch.x / cell; x < (patch.x + patch.width) / cell; x++) {
						int at = y * rowLength + x;
						boolean isShared = round == 1 && pixels.get(at) != patch.kind;
						pixels.put(at, (byte) (isShared ? NOTHING : patch.kind));
					}
				}
			}
		}
	}
}
