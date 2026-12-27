package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiGenericObjectShaderProgram;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBoxGroupShading;

/** Draws the boxes of Distant Horizons, like its clouds and beacon beams, with the program that the pack has for them. */
final class DistantBoxProgram implements IDhApiGenericObjectShaderProgram {
	/** In bytes. */
	private static final int VERTEX_SIZE = 12;

	/** The vertex array, 0 until the first draw. */
	private int vertices;

	@Override
	public boolean overrideThisFrame() {
		return DistantHorizons.part() != null;
	}

	@Override
	public int getId() {
		return DistantHorizons.current().boxes.id();
	}

	@Override
	public void bind(DhApiRenderParam values) {
		if (vertices == 0) {
			vertices = glCreateVertexArrays();
			glEnableVertexArrayAttrib(vertices, 0);
			glVertexArrayAttribBinding(vertices, 0, 0);
			glVertexArrayAttribFormat(vertices, 0, 3, GL_FLOAT, false, 0);
		}
		DistantDraws.use(DistantHorizons.current(), DistantHorizons.current().boxes);
		glBindVertexArray(vertices);
	}

	@Override
	public void unbind() {
		glBindVertexArray(0);
		glUseProgram(0);
	}

	@Override
	public void bindVertexBuffer(int buffer) {
		glVertexArrayVertexBuffer(vertices, 0, buffer, 0, VERTEX_SIZE);
	}

	@Override
	public void fillIndirectUniformData(DhApiRenderParam values, DhApiRenderableBoxGroupShading shading, IDhApiRenderableBoxGroup group,
			DhApiVec3d camera) {
		BoxPlaces.tell(DistantHorizons.current().boxes, group, camera.x, camera.y, camera.z);
	}

	@Override
	public void fillSharedDirectUniformData(DhApiRenderParam values, DhApiRenderableBoxGroupShading shading,
			IDhApiRenderableBoxGroup group, DhApiVec3d camera) {
		throw noInstances();
	}

	@Override
	public void fillDirectUniformData(DhApiRenderParam values, IDhApiRenderableBoxGroup group, DhApiRenderableBox box,
			DhApiVec3d camera) {
		throw noInstances();
	}

	@Override
	public void free() {
		// Belongs to the pipeline
	}

	private static IllegalStateException noInstances() {
		return new IllegalStateException("Only for graphics cards without instances, which no pack runs on");
	}
}
