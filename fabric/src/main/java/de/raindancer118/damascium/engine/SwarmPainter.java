package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;

/**
 * Draws many small pictures or cubes with one command. The card gets their places once per tick and moves them in between. A shader pack
 * wants finished corners, then {@link SwarmCorners} does the same for every picture.
 */
public final class SwarmPainter {
	/**
	 * Of one of them: old place as three floats, color; new place, light of blocks and of the sky, old alpha, mode; picture; old width and
	 * height, new ones; old angles, new ones.
	 */
	public static final int BYTES = 64;
	/** Half of the size of the largest one, in blocks. */
	public static final int LARGEST = 32;

	/** For comparisons: lets Minecraft's shader draw it. */
	public static boolean usesCorners;

	private static final int PLACE = 0;
	private static final int COLOR = 1;
	private static final int NEW_PLACE = 2;
	private static final int LOOK = 3;
	private static final int PICTURE = 4;
	private static final int SIZES = 5;
	private static final int ANGLES = 6;
	private static final int NEW_ANGLES = 7;

	private final boolean isCube;
	private final int sides;
	private int vertexArray;
	private int entries;
	/** Whether {@link #entries} are those of an earlier tick. */
	private boolean isOutdated = true;
	private ByteBufferBuilder corners;

	/** @param isCube whether they are little blocks instead of pictures */
	public SwarmPainter(boolean isCube) {
		this.isCube = isCube;
		sides = isCube ? 6 : 1;
	}

	static Program program(boolean isCube) {
		return isCube ? Program.draw("swarm", "CUBE") : Program.draw("swarm");
	}

	/**
	 * The texture, blending and depth have to be set.
	 *
	 * @param memory with an entry of {@link #BYTES} for each of them
	 * @param isNew whether it has changed since the last time
	 * @param x and y and z where the places are counted from, seen from the camera
	 */
	public void draw(long memory, int count, boolean isNew, float x, float y, float z, float partialTick) {
		if (count == 0) {
			return;
		}
		isOutdated |= isNew;
		RenderSystem.setShader(GameRenderer::getParticleShader);
		RenderSystem.disableCull();
		if (usesCorners || !GpuFeatures.INSTANCES || Shading.isOn() || ReplacedShaders.rain()) {
			drawCorners(memory, count, x, y, z, partialTick);
		} else {
			drawInstances(memory, count, x, y, z, partialTick);
		}
		RenderSystem.enableCull();
	}

	private void drawCorners(long memory, int count, float x, float y, float z, float partialTick) {
		if (corners == null) {
			corners = new ByteBufferBuilder(4 * SwarmCorners.BYTES * 256);
		}
		int most = count * sides * 4;
		long to = corners.reserve(most * SwarmCorners.BYTES);
		SwarmCorners.write(memory, count, isCube, RenderSystem.getModelViewMatrix(), x, y, z, partialTick, to);
		var written = corners.build();
		if (written != null) {
			BufferUploader.drawWithShader(new MeshData(written, new MeshData.DrawState(DefaultVertexFormat.PARTICLE, most,
					VertexFormat.Mode.QUADS.indexCount(most), VertexFormat.Mode.QUADS, VertexFormat.IndexType.least(most))));
		}
	}

	private void drawInstances(long memory, int count, float x, float y, float z, float partialTick) {
		// Gives every texture the place that Minecraft's own shader would read it from
		var shader = RenderSystem.getShader();
		shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
				Minecraft.getInstance().getWindow());
		shader.apply();
		var program = program(isCube);
		program.use();
		program.set("Sampler0", 0);
		program.set("Sampler2", 1);
		program.set("ModelViewMat", RenderSystem.getModelViewMatrix());
		program.set("ProjMat", RenderSystem.getProjectionMatrix());
		program.set("Origin", x, y, z);
		program.set("PartialTick", partialTick);
		program.set("ColorModulator", RenderSystem.getShaderColor());
		program.set("FogShape", RenderSystem.getShaderFogShape().getIndex());
		program.set("FogStart", RenderSystem.getShaderFogStart());
		program.set("FogEnd", RenderSystem.getShaderFogEnd());
		program.set("FogColor", RenderSystem.getShaderFogColor());
		if (entries == 0) {
			create();
		}
		TerrainRenderer.bindVertexArray(vertexArray);
		if (isOutdated) {
			isOutdated = false;
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, entries);
			GL15C.nglBufferData(GL15C.GL_ARRAY_BUFFER, (long) count * BYTES, memory, GL15C.GL_STREAM_DRAW);
		}
		var order = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		order.bind(6 * sides);
		GL31C.glDrawElementsInstanced(GL11C.GL_TRIANGLES, 6 * sides, order.type().asGLType, 0, count);
		shader.clear();
		TerrainRenderer.release();
	}

	private void create() {
		vertexArray = GL30C.glGenVertexArrays();
		entries = GL15C.glGenBuffers();
		TerrainRenderer.bindVertexArray(vertexArray);
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, entries);
		GL30C.glVertexAttribPointer(PLACE, 3, GL11C.GL_FLOAT, false, BYTES, 0);
		GL30C.glVertexAttribPointer(COLOR, 4, GL11C.GL_UNSIGNED_BYTE, true, BYTES, 12);
		GL30C.glVertexAttribPointer(NEW_PLACE, 3, GL11C.GL_FLOAT, false, BYTES, 16);
		GL30C.glVertexAttribIPointer(LOOK, 4, GL11C.GL_UNSIGNED_BYTE, BYTES, 28);
		GL30C.glVertexAttribPointer(PICTURE, 4, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 32);
		GL30C.glVertexAttribPointer(SIZES, 4, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 40);
		GL30C.glVertexAttribPointer(ANGLES, 3, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 48);
		GL30C.glVertexAttribPointer(NEW_ANGLES, 3, GL11C.GL_UNSIGNED_SHORT, true, BYTES, 54);
		for (int i = PLACE; i <= NEW_ANGLES; i++) {
			GL30C.glEnableVertexAttribArray(i);
			Rain.oncePerEntry(i);
		}
	}
}
