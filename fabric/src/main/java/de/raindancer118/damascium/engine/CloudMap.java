package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

/** Where Minecraft's clouds are, as a picture with soft edges. Tells the land below them how much light is left. */
final class CloudMap {
	/** Minecraft leaves out what is thinner. */
	private static final int LEAST_ALPHA = 32;
	/** Half as high as a cloud: the shadow comes from its middle. */
	private static final float MIDDLE = 2;

	private final int texture;
	private final int width;
	private final int height;

	private CloudMap(NativeImage image) {
		width = image.getWidth();
		height = image.getHeight();
		var shares = MemoryUtil.memAlloc(width * height);
		for (int z = 0; z < height; z++) {
			for (int x = 0; x < width; x++) {
				shares.put(x + z * width, (byte) (image.getPixelRGBA(x, z) >>> 24 >= LEAST_ALPHA ? 255 : 0));
			}
		}
		texture = GL11C.glGenTextures();
		GlStateManager._bindTexture(texture);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 1);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
		GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_R8, width, height, 0, GL11C.GL_RED, GL11C.GL_UNSIGNED_BYTE, shares);
		GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 4);
		GlStateManager._bindTexture(0);
		MemoryUtil.memFree(shares);
	}

	/** @return null if there is no such picture */
	static CloudMap read() {
		try (var stream = Minecraft.getInstance().getResourceManager().open(Clouds.TEXTURE); var image = NativeImage.read(stream)) {
			return new CloudMap(image);
		} catch (IOException missing) {
			return null;
		}
	}

	/**
	 * @param cloudHeight of the lower side, in blocks
	 * @param to gets where the camera is in the picture, how much of it a block is, and how far above the camera the clouds are
	 */
	void place(Vec3 camera, float cloudHeight, double ticks, float[] to) {
		to[0] = share((camera.x + ticks * Clouds.SPEED) / Clouds.WIDTH, width);
		to[1] = share(camera.z / Clouds.WIDTH + Clouds.SOUTH, height);
		to[2] = 1 / (Clouds.WIDTH * width);
		to[3] = (float) (cloudHeight + Clouds.ABOVE + MIDDLE - camera.y);
	}

	private static float share(double cells, int size) {
		return (float) ((cells - (double) Mth.lfloor(cells / size) * size) / size);
	}

	void show(int unit) {
		BufferTexture.show(unit, GL11C.GL_TEXTURE_2D, texture);
	}

	void delete() {
		GL11C.glDeleteTextures(texture);
	}
}
