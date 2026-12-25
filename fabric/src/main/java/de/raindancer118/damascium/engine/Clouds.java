package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

/**
 * Minecraft's clouds with the same look. Minecraft draws them twice, as grids that reach across the whole sky and are mostly holes. Here
 * only faces exist that can be seen, near ones first, so one pass is enough.
 */
final class Clouds {
	static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/environment/clouds.png");
	/** In blocks per tick. */
	static final float SPEED = 0.03F;
	/** Of one pixel of the texture, in blocks. */
	static final float WIDTH = 12;
	/** How far south the texture is moved, in pixels. */
	static final float SOUTH = 0.33F;
	/** How many blocks above the height of the dimension they begin. */
	static final float ABOVE = 0.33F;
	private static final float HEIGHT = 4;
	/** Closer to the layer than this, the camera sees clouds from the inside. That is left to Minecraft. */
	private static final float MARGIN = 1;

	private final CloudCells cells = read();
	private final Program program = program();
	private final Buffer faces = new Buffer(1 << 16);
	private final BufferTexture texels = GpuFeatures.OLD ? new BufferTexture(GL30C.GL_RG32UI, 0) : null;
	private final int vertexArray = GL30C.glGenVertexArrays();
	private int count;
	private int lastX = Integer.MIN_VALUE;
	private int lastZ;
	private boolean lastBelow;
	private boolean lastThick;

	static Program program() {
		return Program.draw("clouds", GpuFeatures.OLD ? new String[] {"OLD"} : new String[0]);
	}

	/** @return null if a resource pack brings a texture of another size, its details would get lost */
	private static CloudCells read() {
		try (var stream = Minecraft.getInstance().getResourceManager().open(TEXTURE); var image = NativeImage.read(stream)) {
			return image.getWidth() == CloudCells.SIZE && image.getHeight() == CloudCells.SIZE ? new CloudCells(image.getPixelsRGBA())
					: null;
		} catch (IOException failure) {
			return null;
		}
	}

	/** @return false if Minecraft has to do it */
	boolean draw(Matrix4f view, Matrix4f projection, Vec3 camera, float height, double ticks, Vec3 color, CloudStatus status) {
		float bottom = (float) (height - (float) camera.y + ABOVE);
		boolean below = bottom > 0;
		if (cells == null || bottom < MARGIN && bottom > -HEIGHT - MARGIN) {
			return false;
		}
		double x = wrap((camera.x + ticks * SPEED) / WIDTH);
		double z = wrap(camera.z / WIDTH + SOUTH);
		int cellX = Mth.floor(x);
		int cellZ = Mth.floor(z);
		boolean thick = status == CloudStatus.FANCY;
		if (cellX != lastX || cellZ != lastZ || below != lastBelow || thick != lastThick) {
			lastX = cellX;
			lastZ = cellZ;
			lastBelow = below;
			lastThick = thick;
			int[] built = cells.build(cellX, cellZ, below, thick);
			count = built.length / 2;
			faces.ensure(4L * built.length, false);
			faces.write(built);
		}
		RenderType.clouds().setupRenderState();
		program.use();
		program.set("ModelViewMat", view);
		program.set("ProjMat", projection);
		program.set("Offset", (float) (cellX - x) * WIDTH, bottom, (float) (cellZ - z) * WIDTH);
		program.set("CloudColor", (float) color.x, (float) color.y, (float) color.z);
		program.set("Shaded", thick ? 1 : 0);
		program.set("ColorModulator", RenderSystem.getShaderColor());
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		if (texels == null) {
			faces.bindStorage(0);
		} else {
			texels.bind(program, "Faces", faces);
		}
		TerrainRenderer.bindVertexArray(vertexArray);
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 6 * count);
		TerrainRenderer.release();
		RenderType.clouds().clearRenderState();
		return true;
	}

	private static double wrap(double cells) {
		return cells - Mth.floor(cells / 2048) * 2048;
	}

	void delete() {
		faces.delete();
		if (texels != null) {
			texels.delete();
		}
		GL30C.glDeleteVertexArrays(vertexArray);
	}
}
