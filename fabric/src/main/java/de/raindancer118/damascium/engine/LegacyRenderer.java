package de.raindancer118.damascium.engine;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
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

	private final BufferTexture originTexture = new BufferTexture(GL30C.GL_RGBA32I, 1);
	/** All lengths, all first vertices, and all starts of the indices, which stay 0. Each part has {@link #room} for so many draws. */
	private long draws;
	private int room = 1 << 12;
	/** The first draw of each layer. */
	private final int[] firstDraws = new int[Layer.COUNT];
	/** The deferred layers of this frame are not drawn yet. */
	private boolean hasDeferred;

	LegacyRenderer(Grid grid) {
		super(grid, BufferTexture.most() * Quads.BLOCK, GL30C.glGenVertexArrays(), true);
		draws = MemoryUtil.nmemCallocChecked(room, DRAW_BYTES);
		writeIndices(QuadLists.CHUNK);
	}

	/** @return false if Minecraft has to draw the terrain itself */
	static boolean supported() {
		if (CornerViews.most(1) < LEAST_QUADS || GL11C.glGetInteger(GL20C.GL_MAX_VERTEX_TEXTURE_IMAGE_UNITS) < 3) {
			return false;
		}
		try {
			TerrainPrograms.tryAll();
			return true;
		} catch (IllegalStateException unknown) {
			LoggerFactory.getLogger("Damascium").warn("Minecraft draws the terrain, this graphics card does not take the shaders for it",
					unknown);
			return false;
		}
	}

	@Override
	void attachBuffers() {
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
		writeOrigins(section, mesh.total);
		return true;
	}

	@Override
	void drawOpaque(Viewpoint viewpoint) {
		if (!isSameView || isChanged) {
			isChanged = false;
			listInView(viewpoint.camera());
		}
		drawInView(0, FIRST_DEFERRED, viewpoint);
		hasDeferred = FIRST_DEFERRED < Layer.OPAQUE;
		release();
	}

	private void listInView(Vec3 camera) {
		int most = findInView(camera);
		if (most > room) {
			MemoryUtil.nmemFree(draws);
			room = most + most / 2;
			draws = MemoryUtil.nmemCallocChecked(room, DRAW_BYTES);
		}
		int at = 0;
		for (int layer = 0; layer < Layer.COUNT; layer++) {
			firstDraws[layer] = at;
			writeDraws(layer, draws + 4L * at, 4L * room);
			at += drawCounts[layer];
		}
	}

	@Override
	void drawDeferred(Viewpoint viewpoint) {
		if (hasDeferred) {
			hasDeferred = false;
			drawInView(FIRST_DEFERRED, Layer.OPAQUE, viewpoint);
			release();
		}
	}

	@Override
	void drawTranslucent(RenderType type, int layer, Viewpoint viewpoint) {
		if (drawCounts[layer] == 0) {
			return;
		}
		type.setupRenderState();
		prepareTranslucent(layer, viewpoint);
		drawRuns(layer, 0, drawCounts[layer]);
		release();
		type.clearRenderState();
	}

	@Override
	void drawRuns(int layer, int from, int to) {
		long lengths = draws + 4L * (firstDraws[layer] + from);
		GL32C.nglMultiDrawElementsBaseVertex(GL11C.GL_TRIANGLES, lengths, GL11C.GL_UNSIGNED_INT, draws + 8L * room, to - from,
				lengths + 4L * room);
	}

	@Override
	void prepare(Program program, int layer, Viewpoint viewpoint) {
		super.prepare(program, layer, viewpoint);
		originTexture.bind(program, "Origins", origins);
	}

	@Override
	void delete() {
		super.delete();
		originTexture.delete();
		MemoryUtil.nmemFree(draws);
	}
}
