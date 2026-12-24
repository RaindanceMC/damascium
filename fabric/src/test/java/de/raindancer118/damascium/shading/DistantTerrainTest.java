package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Glslang;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RealPackTest;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.Stage;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DistantTerrainTest {
	@TempDir
	Path folder;

	private static String corners(boolean areListed) {
		return Sources.lines(FarTerrain.inputs(areListed));
	}

	/** Nothing comes from an attribute, the corners are in storage buffers. */
	@Test
	void aRealPackFindsTheCornersOfFarTerrain() throws Exception {
		RealPackTest.needsThePack();
		try (var pack = RealPackTest.open(RealPackTest.saved(), true)) {
			for (var dimension : List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")) {
				var programs = pack.dimension(dimension);
				var opaque = programs.program(ProgramId.DH_TERRAIN).translate(DistantInputs.opaqueTerrain(corners(true)), AlphaTest.OFF);
				check(opaque);
				assertTrue(vertex(opaque).contains("damascium_list["));
				var water = programs.program(ProgramId.DH_WATER).translate(DistantInputs.terrain(corners(false)), AlphaTest.OFF);
				check(water);
				assertFalse(vertex(water).contains("damascium_list"));
				assertFalse(vertex(water).contains("damascium_moved"), "nobody tests water, so it reports nothing");
			}
		}
	}

	private void check(Shader shader) throws Exception {
		assertNull(Glslang.check(folder, shader));
		assertEquals(0, vertex(shader).lines().filter(line -> line.matches("\\s*in\\s.*")).count());
		assertTrue(shader.blocks.size() >= 3);
	}

	private static String vertex(Shader shader) {
		return shader.sources.get(Stage.VERTEX);
	}
}
