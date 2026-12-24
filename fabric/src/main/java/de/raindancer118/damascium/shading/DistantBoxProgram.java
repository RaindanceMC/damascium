package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiGenericObjectShaderProgram;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBoxGroupShading;
import net.minecraft.util.Mth;

/** Draws the boxes of Distant Horizons, like its clouds and beacon beams, with the program that the pack has for them. */
final class DistantBoxProgram implements IDhApiGenericObjectShaderProgram {
	/** In bytes. */
	private static final int VERTEX_SIZE = 12;
	// The places in the list of the uniforms of a DistantTerrain.Part. Behind a chunk follows where in it.
	private static final int GROUP_CHUNK = 0;
	private static final int CAMERA_CHUNK = 2;
	private static final int LIGHT = 4;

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
		var boxes = DistantHorizons.current().boxes;
		var origin = group.getOriginBlockPos();
		split(boxes, GROUP_CHUNK, origin.x, origin.y, origin.z);
		split(boxes, CAMERA_CHUNK, camera.x, camera.y, camera.z);
		glProgramUniform2f(boxes.id(), boxes.location(LIGHT), group.getBlockLight(), group.getSkyLight());
	}

	/** So far away a float is too coarse for the place of a block, so the chunk and the place in it go apart. */
	private static void split(DistantTerrain.Part boxes, int uniform, double x, double y, double z) {
		int chunkX = Mth.floor(x / 16);
		int chunkY = Mth.floor(y / 16);
		int chunkZ = Mth.floor(z / 16);
		glProgramUniform3i(boxes.id(), boxes.location(uniform), chunkX, chunkY, chunkZ);
		glProgramUniform3f(boxes.id(), boxes.location(uniform + 1), (float) (x - chunkX * 16.0), (float) (y - chunkY * 16.0),
				(float) (z - chunkZ * 16.0));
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
