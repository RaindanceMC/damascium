package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.LoggerFactory;

/**
 * Terrain with nothing newer than OpenGL 3.3. The processor finds out what is in view, and one call per layer draws all of it. See
 * docs/PROOF.md, lemma 29.
 */
final class LegacyRenderer extends TerrainRenderer {
	/** With less room than this, a view distance of a few chunks would already be too much. */
	private static final int LEAST_QUADS = 1 << 20;
	/** Per draw: how long it is, its first vertex, and where its indices start, which is always 0. */
	private static final int DRAW_BYTES = 4 + 4 + 8;

	private final BufferTexture origins = new BufferTexture(GL30C.GL_RGBA32I, 1);
	private final int[] drawsOf = new int[Layer.COUNT];
	private int room = 1 << 12;
	private long draws = MemoryUtil.nmemCallocChecked(room, DRAW_BYTES);
	/** Whether the draws are still those of the last frame, and those of the last opaque layer were not drawn yet. */
	private boolean waits;

	LegacyRenderer(Grid grid) {
		super(grid, BufferTexture.most() * Quads.BLOCK, GL30C.glGenVertexArrays(), true);
		index(QuadLists.CHUNK);
	}

	/** @return false if Minecraft has to draw the terrain itself */
	static boolean supported() {
		if (CornerViews.most(1) < LEAST_QUADS || GL11C.glGetInteger(GL20C.GL_MAX_VERTEX_TEXTURE_IMAGE_UNITS) < 3) {
			return false;
		}
		try {
			tryPrograms();
			return true;
		} catch (IllegalStateException unknown) {
			LoggerFactory.getLogger("Damascium").warn("Minecraft draws the terrain, this graphics card does not take the shaders for it",
					unknown);
			return false;
		}
	}

	@Override
	void connect() {
		bindVertexArray(vertexArray);
		corners.buffer.bind(GL15C.GL_ARRAY_BUFFER);
		GL20C.glEnableVertexAttribArray(0);
		GL30C.glVertexAttribIPointer(0, Quads.CORNER_INTS, GL11C.GL_UNSIGNED_INT, 4 * Quads.CORNER_INTS, 0);
		indices.bind(GL15C.GL_ELEMENT_ARRAY_BUFFER);
		release();
		GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, 0);
	}

	@Override
	boolean store(Section section, Mesh mesh) {
		if (!super.store(section, mesh)) {
			return false;
		}
		place(section, mesh.total);
		return true;
	}

	@Override
	void drawOpaque(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!sameView || changed) {
			changed = false;
			list(camera);
		}
		drawInView(0, AT_ONCE, view, projection, camera);
		waits = true;
		release();
	}

	private void list(Vec3 camera) {
		int most = lookAround(camera);
		if (most > room) {
			MemoryUtil.nmemFree(draws);
			room = most + most / 2;
			draws = MemoryUtil.nmemCallocChecked(room, DRAW_BYTES);
		}
		int at = 0;
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			drawsOf[layer] = at;
			write(layer, draws + 4L * at, 4L * room);
			at += drawCounts[layer];
		}
	}

	@Override
	void drawLeftovers(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (waits && AT_ONCE < Layer.OPAQUE) {
			drawInView(AT_ONCE, Layer.OPAQUE, view, projection, camera);
			release();
		}
		waits = false;
	}

	@Override
	void drawBlended(RenderType type, int layer, Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (drawCounts[layer] == 0) {
			return;
		}
		type.setupRenderState();
		prepareBlended(layer, view, projection, camera);
		drawRuns(layer, 0, drawCounts[layer]);
		release();
		type.clearRenderState();
	}

	@Override
	void drawRuns(int layer, int from, int to) {
		long lengths = draws + 4L * (drawsOf[layer] + from);
		GL32C.nglMultiDrawElementsBaseVertex(GL11C.GL_TRIANGLES, lengths, GL11C.GL_UNSIGNED_INT, draws + 8L * room, to - from,
				lengths + 4L * room);
	}

	@Override
	void prepare(Program program, Matrix4f view, Matrix4f projection, Vec3 camera) {
		super.prepare(program, view, projection, camera);
		origins.bind(program, "Origins", blocks);
	}

	@Override
	void delete() {
		super.delete();
		origins.delete();
		MemoryUtil.nmemFree(draws);
	}
}
