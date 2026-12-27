package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * Tells dh_generic where a group of boxes is. So far away a float is too coarse for the place of a block, so the chunk and the place in it
 * go apart.
 */
final class BoxPlaces {
	/** What it needs to know. Behind a chunk follows where in it. */
	static final List<String> UNIFORMS = List.of("iris_GroupChunk", "iris_GroupInChunk", "iris_CameraChunk", "iris_CameraInChunk",
			"iris_BoxLight");
	private static final int GROUP = 0;
	private static final int CAMERA = 2;
	private static final int LIGHT = 4;
	private static final int CHUNK = 16;

	private BoxPlaces() {}

	/** @param x the camera, like the next two */
	static void tell(DistantTerrain.Part boxes, IDhApiRenderableBoxGroup group, double x, double y, double z) {
		var origin = group.getOriginBlockPos();
		split(boxes, GROUP, origin.x, origin.y, origin.z);
		split(boxes, CAMERA, x, y, z);
		glProgramUniform2f(boxes.id(), boxes.location(LIGHT), group.getBlockLight(), group.getSkyLight());
	}

	private static void split(DistantTerrain.Part boxes, int uniform, double x, double y, double z) {
		glProgramUniform3i(boxes.id(), boxes.location(uniform), chunk(x), chunk(y), chunk(z));
		glProgramUniform3f(boxes.id(), boxes.location(uniform + 1), inChunk(x), inChunk(y), inChunk(z));
	}

	static int chunk(double blocks) {
		return Mth.floor(blocks / CHUNK);
	}

	static float inChunk(double blocks) {
		return (float) (blocks - chunk(blocks) * (double) CHUNK);
	}
}
