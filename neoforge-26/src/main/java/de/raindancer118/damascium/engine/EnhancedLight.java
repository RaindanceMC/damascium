package de.raindancer118.damascium.engine;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.config.NeoForgeClientConfig;

/**
 * Light the way NeoForge works it out, unless its settings ask for Minecraft's. Sides of whole blocks come from the numbers in
 * {@link Region}, for all other quads NeoForge has to do it. See docs/PROOF.md, lemma 44.
 */
final class EnhancedLight extends BlockLight {
	private static final int BLOCK = 0xFF;
	private static final int SKY = 0xFF0000;

	private final SlantedLight slanted = new SlantedLight();
	private final float[] shade = new float[4];
	private final int[] light = new int[4];
	private boolean isOn;
	/** Whether {@link #slanted} knows that there is another block now. */
	private boolean isTold;

	EnhancedLight(QuadShading shades) {
		super(shades);
	}

	@Override
	void begin(Region region, BlockTraits traits, BlockPos pos, int index) {
		super.begin(region, traits, pos, index);
		isOn = NeoForgeClientConfig.INSTANCE.enhancedLighting.getAsBoolean();
		isTold = false;
	}

	/** NeoForge looks at where a slanted quad really points. */
	@Override
	void flat(PackedQuad quad, int light) {
		if (!isOn || quad.isSide) {
			super.flat(quad, light);
			return;
		}
		slanted().flat(quad, this, light);
	}

	@Override
	void smooth(PackedQuad quad, boolean outside) {
		if (!isOn) {
			super.smooth(quad, outside);
			return;
		}
		if (!quad.isSide) {
			slanted().smooth(quad, this);
			return;
		}
		if (isNext(quad, outside)) {
			corners(quad.direction, outside);
		}
		float brightness = region.shade(quad);
		for (int i = 0; i < 4; i++) {
			int corner = quad.corner[i];
			shades.set(i, Math.clamp(shade[corner] * brightness, 0.0F, 1.0F), light[corner]);
		}
	}

	private SlantedLight slanted() {
		if (!isTold) {
			isTold = true;
			slanted.begin();
		}
		return slanted;
	}

	/** Unlike Minecraft it looks at nothing but the four blocks that meet at a corner. */
	private void corners(int side, boolean outside) {
		int middle = outside ? index + STEP[side] : index;
		int[] along = PackedQuad.ALONG[side];
		for (int i = 0; i < 4; i++) {
			int toOne = STEP[along[i >> 1]];
			int toTwo = STEP[along[2 + (i & 1)]];
			long one = region.cell(middle + toOne);
			long two = region.cell(middle + toTwo);
			long between = ((one | two) & Region.LETS_LIGHT_BY) == 0 ? one : region.cell(middle + toOne + toTwo);
			long own = region.cell(middle);
			shade[i] = (Region.shade(two) + Region.shade(one) + Region.shade(between) + Region.shade(own)) * 0.25F;
			light[i] = blend((int) one, (int) two, (int) between, (int) own);
		}
	}

	/** Blocks without light inside count as the darkest of the others. */
	private static int blend(int one, int two, int between, int own) {
		int block = blend(one, two, between, own, BLOCK);
		return block | blend(one, two, between, own, SKY);
	}

	private static int blend(int one, int two, int between, int own, int part) {
		int least = Math.min(Math.min(open(one, part), open(two, part)), Math.min(open(between, part), open(own, part)));
		least = least == Integer.MAX_VALUE ? 0 : least;
		return Math.max(one & part, least) + Math.max(two & part, least) + Math.max(between & part, least)
				+ Math.max(own & part, least) >> 2
				& part;
	}

	private static int open(int cell, int part) {
		return (cell & Region.LETS_LIGHT_BY) == 0 ? Integer.MAX_VALUE : cell & part;
	}
}
