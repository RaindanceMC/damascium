package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiGenericRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiGenericObjectVertexBufferContainer;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shaders.DistantInputs;
import java.nio.ByteBuffer;
import java.util.List;
import org.lwjgl.system.MemoryUtil;

/** Draws the boxes of Distant Horizons, like its clouds and beacon beams, with the program that the pack has for them. */
final class DistantBoxes implements IDhApiGenericRenderer {
	/** The sides in the order of {@link DistantInputs#boxes}, each seen from outside and against the clock. */
	static final float[] CORNERS = {
		1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0,
		0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1,
		0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0,
		1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1,
		0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1,
		0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0};
	private static final int SIDES = 6;
	private static final int PER_SIDE = 6;
	private static final int CORNER_BYTES = 3 * Float.BYTES;
	/** What is the same for the whole box: color, size, chunk, place in it and material. */
	static final int BOX_BYTES = 4 + 3 * Float.BYTES + 3 * Integer.BYTES + 3 * Float.BYTES + Integer.BYTES;

	/** The vertex array, 0 until the first draw. */
	private int vertices;
	private boolean isBound;

	/** The boxes of one group on the graphics card. Distant Horizons fills in another one as soon as they change. */
	static final class Group implements IDhApiGenericObjectVertexBufferContainer {
		private volatile EState state = EState.NEW;
		/** Until it is on the graphics card, null otherwise. */
		private ByteBuffer waiting;
		private int buffer;
		private int count;

		@Override
		public void updateCpuSideVertexData(List<DhApiRenderableBox> boxes) {
			MemoryUtil.memFree(waiting);
			waiting = MemoryUtil.memAlloc(boxes.size() * BOX_BYTES);
			boxes.forEach(box -> write(box, waiting));
			waiting.flip();
		}

		@Override
		public void uploadDataToGpu() {
			glDeleteBuffers(buffer);
			buffer = 0;
			count = waiting == null ? 0 : waiting.remaining() / BOX_BYTES;
			if (count > 0) {
				buffer = glCreateBuffers();
				glNamedBufferStorage(buffer, waiting, 0);
			}
			MemoryUtil.memFree(waiting);
			waiting = null;
		}

		@Override
		public EState getState() {
			return state;
		}

		@Override
		public void setState(EState state) {
			this.state = state;
		}

		@Override
		public void close() {
			glDeleteBuffers(buffer);
			buffer = 0;
			count = 0;
			MemoryUtil.memFree(waiting);
			waiting = null;
		}
	}

	static void write(DhApiRenderableBox box, ByteBuffer out) {
		var from = box.minPos;
		var to = box.maxPos;
		var color = box.color;
		out.put((byte) color.getRed()).put((byte) color.getGreen()).put((byte) color.getBlue()).put((byte) color.getAlpha());
		out.putFloat((float) (to.x - from.x)).putFloat((float) (to.y - from.y)).putFloat((float) (to.z - from.z));
		out.putInt(BoxPlaces.chunk(from.x)).putInt(BoxPlaces.chunk(from.y)).putInt(BoxPlaces.chunk(from.z));
		out.putFloat(BoxPlaces.inChunk(from.x)).putFloat(BoxPlaces.inChunk(from.y)).putFloat(BoxPlaces.inChunk(from.z));
		out.putInt(box.material);
	}

	@Override
	public void preRender(DhApiRenderParam values) {
		isBound = false;
	}

	@Override
	public void render(DhApiRenderParam values, IDhApiRenderableBoxGroup group) {
		if (DistantHorizons.part() == null || !(group.getRenderVertexBufferContainer() instanceof Group boxes) || boxes.count == 0) {
			return;
		}
		var distant = DistantHorizons.current();
		if (!isBound) {
			isBound = true;
			bind(distant);
		}
		var camera = distant.pipeline.world.camera();
		BoxPlaces.tell(distant.boxes, group, camera.x, camera.y, camera.z);
		glVertexArrayVertexBuffer(vertices, 1, boxes.buffer, 0, BOX_BYTES);
		glDrawElementsInstanced(GL_TRIANGLES, SIDES * PER_SIDE, GL_UNSIGNED_SHORT, 0, boxes.count);
	}

	private void bind(DistantTerrain distant) {
		if (vertices == 0) {
			vertices = vertices();
		}
		GameState.enableDepthTest();
		GameState.depthMask(true);
		GameState.depthFunc(GL_LEQUAL);
		GameState.enableCull();
		GameState.enableBlend();
		GameState.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
		DistantDraws.use(distant, distant.boxes);
		GlState._glBindVertexArray(vertices);
	}

	private static int vertices() {
		int vertices = glCreateVertexArrays();
		int corners = glCreateBuffers();
		glNamedBufferStorage(corners, CORNERS, 0);
		glVertexArrayVertexBuffer(vertices, 0, corners, 0, CORNER_BYTES);
		int indices = glCreateBuffers();
		glNamedBufferStorage(indices, indices(), 0);
		glVertexArrayElementBuffer(vertices, indices);
		glVertexArrayBindingDivisor(vertices, 1, 1);
		glVertexArrayAttribFormat(vertices, 0, 3, GL_FLOAT, false, 0);
		int offset = 0;
		glVertexArrayAttribFormat(vertices, 1, 4, GL_UNSIGNED_BYTE, true, offset);
		offset += 4;
		glVertexArrayAttribFormat(vertices, 2, 3, GL_FLOAT, false, offset);
		offset += 3 * Float.BYTES;
		glVertexArrayAttribIFormat(vertices, 3, 3, GL_INT, offset);
		offset += 3 * Integer.BYTES;
		glVertexArrayAttribFormat(vertices, 4, 3, GL_FLOAT, false, offset);
		offset += 3 * Float.BYTES;
		glVertexArrayAttribIFormat(vertices, 5, 1, GL_INT, offset);
		for (int attribute = 0; attribute < DistantInputs.BOXES.size(); attribute++) {
			glEnableVertexArrayAttrib(vertices, attribute);
			glVertexArrayAttribBinding(vertices, attribute, attribute == 0 ? 0 : 1);
		}
		return vertices;
	}

	/** Two triangles for each side. */
	private static short[] indices() {
		var indices = new short[SIDES * PER_SIDE];
		int[] ofSide = {0, 1, 2, 2, 3, 0};
		for (int i = 0; i < indices.length; i++) {
			indices[i] = (short) (i / PER_SIDE * 4 + ofSide[i % PER_SIDE]);
		}
		return indices;
	}

	@Override
	public void postRender(DhApiRenderParam values) {
		// Whoever draws the pass cleans up behind all of it
	}

	@Override
	public void close() {
		// Stays as long as the game
	}
}
