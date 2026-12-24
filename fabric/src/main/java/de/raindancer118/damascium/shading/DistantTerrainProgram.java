package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShaderProgram;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import de.raindancer118.damascium.shaders.DistantInputs;

/** Draws the terrain of Distant Horizons with the program that the pack has for it. */
final class DistantTerrainProgram implements IDhApiShaderProgram {
	/** In bytes. */
	private static final int VERTEX_SIZE = 16;
	/** The place of a section in the list of the uniforms of a {@link DistantTerrain.Part}. */
	private static final int OFFSET = 0;

	/** The vertex array, 0 until the first draw. */
	private int vertices;

	@Override
	public boolean overrideThisFrame() {
		return DistantHorizons.part() != null;
	}

	@Override
	public int getId() {
		return DistantHorizons.part().id();
	}

	@Override
	public void bind() {
		if (vertices == 0) {
			vertices = createVertices();
		}
		glUseProgram(DistantHorizons.part().id());
		glBindVertexArray(vertices);
	}

	/** The attributes of {@link DistantInputs#TERRAIN}. */
	private static int createVertices() {
		int vertices = glCreateVertexArrays();
		for (int i = 0; i < 3; i++) {
			glEnableVertexArrayAttrib(vertices, i);
			glVertexArrayAttribBinding(vertices, i, 0);
		}
		glVertexArrayAttribIFormat(vertices, 0, 4, GL_UNSIGNED_SHORT, 0);
		glVertexArrayAttribFormat(vertices, 1, 4, GL_UNSIGNED_BYTE, true, 8);
		glVertexArrayAttribIFormat(vertices, 2, 4, GL_UNSIGNED_BYTE, 12);
		return vertices;
	}

	@Override
	public void unbind() {
		glBindVertexArray(0);
		glUseProgram(0);
	}

	@Override
	public void fillUniformData(DhApiRenderParam values) {
		// All of them are set before the first draw of a pass
	}

	@Override
	public void setModelOffsetPos(DhApiVec3f offset) {
		glProgramUniform3f(DistantHorizons.part().id(), DistantHorizons.part().location(OFFSET), offset.x, offset.y, offset.z);
	}

	@Override
	public void bindVertexBuffer(int buffer) {
		glVertexArrayVertexBuffer(vertices, 0, buffer, 0, VERTEX_SIZE);
	}

	@Override
	public void free() {
		// Belongs to the pipeline
	}
}
