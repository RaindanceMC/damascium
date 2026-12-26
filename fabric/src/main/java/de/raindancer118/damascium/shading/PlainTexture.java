package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.engine.FarTextures;
import net.minecraft.resources.ResourceLocation;

/** What far terrain has instead of the atlas, see {@code DistantInputs.nearby}: a white texel, and one with the mean of water nearby. */
final class PlainTexture {
	private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
	private static final int WHITE = 0xFFFFFFFF;

	/** 0 until somebody needs it. */
	private int texture;
	private int water = WHITE;

	/** Only on the render thread. */
	int texture() {
		if (texture == 0) {
			texture = glCreateTextures(GL_TEXTURE_2D);
			glTextureStorage2D(texture, 1, GL_RGBA8, 2, 1);
			GlTextures.setSampling(texture, GL_NEAREST);
			write(0, WHITE);
			write(1, water);
		}
		var mean = FarTextures.mean(WATER);
		if (mean != null && water != abgr(mean)) {
			water = abgr(mean);
			write(1, water);
		}
		return texture;
	}

	private void write(int texel, int color) {
		glTextureSubImage2D(texture, 0, texel, 0, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, new int[] {color});
	}

	private static int abgr(float[] color) {
		int packed = 0;
		for (int i = 0; i < color.length; i++) {
			packed |= Math.round(Math.clamp(color[i], 0, 1) * 255) << 8 * i;
		}
		return packed;
	}

	void delete() {
		glDeleteTextures(texture);
	}
}
