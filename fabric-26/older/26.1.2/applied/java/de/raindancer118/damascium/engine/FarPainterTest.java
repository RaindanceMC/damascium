package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.vulkan.Software;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.server.Bootstrap;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** See docs/proof/horizon.md, 6. The shaders of the atmosphere are tried next to it. */
class FarPainterTest {
	private static final float FAR = 512;
	private static final float REACH = 6000;
	private static final int ALL = Mood.AIR | Mood.CLOUDED | Mood.MIRROR | Mood.SWAY | Mood.LAMPS;

	@Test
	void theGraphicsCardTakesAllOfIt() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var device = Software.open();
		try (var files = Given.files()) {
			var shaders = Given.shaders(files);
			for (int mood : new int[] {0, ALL}) {
				var pipelines = FarPainter.pipelines(mood);
				for (var layer : ChunkSectionLayer.values()) {
					for (var reading : Pipelines.readings(layer)) {
						pipelines.add(Pipelines.of(layer, layer.pipeline(), reading, Mood.of(Layer.of(layer), mood)));
					}
				}
				for (var pipeline : pipelines) {
					assertTrue(device.precompilePipeline(pipeline, shaders).isValid(), pipeline.getLocation().toString());
				}
			}
		}
	}

	private static float depth(Matrix4f projection, float distance) {
		var at = projection.transform(new Vector4f(3, 2, -distance, 1));
		return at.z / at.w;
	}

	@Test
	void theOtherPictureBeginsAndEndsElsewhere() {
		// The camera may be shaken
		var projection = new Matrix4f().perspective(1.2F, 1.7F, 0.05F, FAR).rotateZ(0.02F);
		var change = FarPainter.change(FAR, REACH);
		var farther = FarPainter.stretched(projection, change);
		assertEquals(-1, depth(farther, 4), 1e-3);
		assertEquals(1, depth(farther, REACH), 1e-5);
		for (float distance : new float[] {8, 100, 400}) {
			assertEquals(depth(projection, distance), (depth(farther, distance) - change.y) / change.x, 1e-5, "at " + distance);
		}
		assertEquals(0, projection.getRow(0, new Vector4f()).distance(farther.getRow(0, new Vector4f())));
		assertEquals(0, projection.getRow(3, new Vector4f()).distance(farther.getRow(3, new Vector4f())));
	}
}
