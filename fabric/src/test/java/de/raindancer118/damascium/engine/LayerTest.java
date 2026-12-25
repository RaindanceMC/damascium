package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LayerTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void layersOfOtherModsDoNotDrawGlassAndWaterOnceMore() {
		var added = RenderType.lines();
		assertEquals(Layer.TRANSLUCENT, Layer.of(added), "its blocks are drawn with the glass");
		assertFalse(Layer.isMinecrafts(added));
		for (var type : RenderType.chunkBufferLayers()) {
			assertTrue(Layer.isMinecrafts(type));
		}
	}
}
