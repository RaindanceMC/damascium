package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import de.raindancer118.damascium.engine.GlState;
import de.raindancer118.damascium.shaders.Matrices;
import java.util.IdentityHashMap;
import java.util.Map;

/** Since 26.3 Minecraft draws enchanted things together with what glitters on them. Packs have a program for each of both. */
final class Glint {
	/** Of what {@link Matrices#DECLARATIONS} has first, in bytes. */
	private static final int TEXTURE_MATRIX = 64;
	private static final int SIZE = 160;
	private static final float[] NO_MOVE = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
	/** What makes the things of each pipeline glitter, null if nothing does. */
	private static final Map<RenderPipeline, GamePipeline> ALL = new IdentityHashMap<>();
	/** What the thing itself is drawn with, 0 until there is one. */
	private static int still;

	private Glint() {}

	/** @return null if that does not glitter */
	static GamePipeline of(RenderPipeline pipeline) {
		if (!ALL.containsKey(pipeline)) {
			ALL.put(pipeline, pipeline.getShaderDefines().flags().contains("GLINT")
					? new GamePipeline("rendertype_entity_glint", places(pipeline.getVertexFormatBinding(0)))
					: null);
		}
		return ALL.get(pipeline);
	}

	/** Some items say themselves where on the picture of the glint each corner is. */
	static VertexFormat places(VertexFormat format) {
		var position = format.getElement("Position");
		var places = format.contains("UV3") ? format.getElement("UV3") : format.getElement("UV0");
		return VertexFormat.builder(0).addAttribute("Position", position.offset(), 0, position.format(), 1)
				.addAttribute("UV0", places.offset(), format.getVertexSize() - places.offset(), places.format(), 1).build();
	}

	/** The matrix for textures only moves the glint, not the picture of the thing below. */
	static void leaveOut(GpuBufferSlice transforms) {
		if (still == 0) {
			still = glCreateBuffers();
			glNamedBufferStorage(still, SIZE, GL_DYNAMIC_STORAGE_BIT);
		}
		glCopyNamedBufferSubData(((GlBuffer) transforms.buffer()).handle(), still, transforms.offset(), 0, SIZE);
		glNamedBufferSubData(still, TEXTURE_MATRIX, NO_MOVE);
		glBindBufferBase(GL_UNIFORM_BUFFER, Matrices.TRANSFORMS, still);
	}

	/** Only brightens what was just drawn, like in Minecraft before that. */
	static void mix() {
		GlState._disableCull();
		GlState._enableDepthTest();
		GlState._depthFunc(GL_EQUAL);
		GlState._depthMask(false);
		GlState._enableBlend(0);
		GlState._blendFuncSeparate(GL_SRC_COLOR, GL_ONE, GL_ZERO, GL_ONE);
		Blending.restore();
	}
}
