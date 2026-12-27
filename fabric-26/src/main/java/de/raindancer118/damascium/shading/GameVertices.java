package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlConst;
import de.raindancer118.damascium.engine.GlState;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Tells the graphics card where the vertices of Minecraft are. Its own arrays only know what its own shaders read, and in the order of
 * those. Here each element has the number that it has in the format, like {@link Sources#attributes} has it.
 */
final class GameVertices {
	private static final Map<VertexFormat, GameVertices> ALL = new IdentityHashMap<>();
	private final int id = glCreateVertexArrays();
	private final int size;

	private GameVertices(VertexFormat format) {
		size = format.getVertexSize();
		int place = 0;
		for (var element : format.getElements()) {
			int parts = GlConst.toGlExternalId(element.format());
			int type = GlConst.toGlType(element.format());
			if (GlConst.isGlFormatInteger(parts)) {
				glVertexArrayAttribIFormat(id, place, GlConst.glFormatChannelCount(parts), type, element.offset());
			} else {
				glVertexArrayAttribFormat(id, place, GlConst.glFormatChannelCount(parts), type,
						GlConst.isFormatNormalized(element.format()),
						element.offset());
			}
			glVertexArrayAttribBinding(id, place, 0);
			glEnableVertexArrayAttrib(id, place++);
		}
	}

	static GameVertices of(VertexFormat format) {
		var known = ALL.get(format);
		if (known == null) {
			known = new GameVertices(format);
			ALL.put(format, known);
		}
		return known;
	}

	/**
	 * The array has to be bound before its buffers change. The thread of NVIDIA's driver otherwise misses the indices and looks for them in
	 * the memory of the game, where it finds nothing or crashes.
	 *
	 * @param indices 0 without any
	 */
	void bind(GpuBufferSlice vertices, int indices) {
		GlState._glBindVertexArray(id);
		if (size > 0) {
			glBindVertexBuffer(0, ((GlBuffer) vertices.buffer()).handle(), vertices.offset(), size);
		}
		glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, indices);
	}
}
