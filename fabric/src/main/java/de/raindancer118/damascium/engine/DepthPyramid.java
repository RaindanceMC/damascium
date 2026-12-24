package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/**
 * Smaller and smaller copies of the depth of a picture. Each texel holds the farthest depth of all pixels it covers, so a few reads tell
 * whether a whole box is hidden.
 */
final class DepthPyramid {
	/** A texel of the first level covers 8 x 8 pixels, one of the last 256 x 256. */
	static final int LEVELS = 6;
	private static final int LEVELS_PER_PASS = 3;
	private static final int GROUP_TEXELS = 4;

	private final int sourceUnit;
	private final int unit;
	private final Program shrink = shrink();
	private final Program shrinkFurther = shrinkFurther();
	private int texture;
	private int width;
	private int height;

	/**
	 * @param sourceUnit the texture unit for the depth itself
	 * @param unit where the pyramid is bound from the first {@link #build} on
	 */
	DepthPyramid(int sourceUnit, int unit) {
		this.sourceUnit = sourceUnit;
		this.unit = unit;
	}

	static Program shrink() {
		return Program.compute("pyramid");
	}

	static Program shrinkFurther() {
		return Program.compute("pyramid", "CONTINUED");
	}

	/** @param depthTexture of a picture with this size in pixels */
	void build(int depthTexture, int fromWidth, int fromHeight) {
		resize((fromWidth + 7) / 8, (fromHeight + 7) / 8);
		GL45C.glBindTextureUnit(sourceUnit, depthTexture);
		GL45C.glBindTextureUnit(unit, texture);
		reduce(shrink, sourceUnit, 0, fromWidth, fromHeight, width, height);
		reduce(shrinkFurther, unit, LEVELS_PER_PASS, width + 3 >> 2, height + 3 >> 2, width + 7 >> 3, height + 7 >> 3);
	}

	private void resize(int newWidth, int newHeight) {
		if (newWidth == width && newHeight == height) {
			return;
		}
		width = newWidth;
		height = newHeight;
		GL11C.glDeleteTextures(texture);
		// Powers of two halve evenly, so every texel covers exactly four of the level below
		int size = Math.max(1 << LEVELS - 1, Integer.highestOneBit(Math.max(width, height) * 2 - 1));
		texture = GL45C.glCreateTextures(GL11C.GL_TEXTURE_2D);
		GL45C.glTextureStorage2D(texture, LEVELS, GL30C.GL_R32F, size, size);
		GL45C.glTextureParameteri(texture, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_NEAREST);
		GL45C.glTextureParameteri(texture, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
		for (int level = 0; level < LEVELS; level++) {
			GL44C.glClearTexImage(texture, level, GL11C.GL_RED, GL11C.GL_FLOAT, (ByteBuffer) null);
		}
	}

	/**
	 * Writes three levels at once.
	 * @param first the largest of them
	 */
	private void reduce(Program program, int source, int first, int fromWidth, int fromHeight, int toWidth, int toHeight) {
		program.use();
		program.set("Source", source);
		program.set("Level", Math.max(0, first - 1));
		program.set("SourceSize", fromWidth, fromHeight);
		for (int i = 0; i < LEVELS_PER_PASS; i++) {
			GL42C.glBindImageTexture(i, texture, first + i, false, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R32F);
		}
		GL43C.glDispatchCompute((toWidth + GROUP_TEXELS - 1) / GROUP_TEXELS, (toHeight + GROUP_TEXELS - 1) / GROUP_TEXELS, 1);
		GL42C.glMemoryBarrier(GL42C.GL_TEXTURE_FETCH_BARRIER_BIT);
	}

	void delete() {
		GL11C.glDeleteTextures(texture);
	}
}
