package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.DistantInputs;
import de.raindancer118.damascium.shaders.Glslang;
import de.raindancer118.damascium.shaders.Haze;
import de.raindancer118.damascium.shaders.OwnPackTest;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RealPackTest;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.Stage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DistantTerrainTest {
	@TempDir
	Path folder;

	private static String corners(boolean areListed) {
		return Sources.lines(FarTerrain.inputs(areListed, false));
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
				checkDepth(opaque);
				assertTrue(vertex(opaque).contains("damascium_list["));
				assertTrue(opaque.sources.get(Stage.FRAGMENT).contains("damascium_times(glColor, damascium_patterned("));
				var plants = DistantInputs.plants(Sources.lines(FarTerrain.inputs(true, true)));
				var colored = programs.program(ProgramId.DH_TERRAIN).translate(plants, AlphaTest.OFF);
				check(colored);
				checkDepth(colored);
				assertTrue(colored.depthOnly().sources.get(Stage.FRAGMENT).contains("discard"), "a hole hides nothing");
				var water = programs.program(ProgramId.DH_WATER).translate(DistantInputs.water(corners(false), true), AlphaTest.OFF);
				check(water);
				var shadow = programs.program(ProgramId.DH_SHADOW);
				if (shadow != null) {
					check(shadow.translate(DistantInputs.terrain(corners(false)), AlphaTest.OFF));
				}
				assertFalse(vertex(water).contains("damascium_list"));
				assertFalse(vertex(water).contains("damascium_moved"), "nobody tests water, so it reports nothing");
			}
		}
	}

	@Test
	void theOwnPackColorsItPixelByPixel() throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		for (var saved : OwnPackTest.profiles()) {
			try (var pack = OwnPackTest.open(saved, true)) {
				for (var dimension : List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")) {
					var program = pack.dimension(dimension).program(ProgramId.DH_TERRAIN);
					checkDepth(program.translate(DistantInputs.opaqueTerrain(corners(true)), AlphaTest.OFF));
					checkDepth(program.translate(DistantInputs.plants(Sources.lines(FarTerrain.inputs(true, true))), AlphaTest.OFF));
				}
			}
		}
	}

	/** The settings for haze and water do something with it. */
	@Test
	void aRealPackLetsThePlayerChangeItsLook() throws Exception {
		RealPackTest.needsThePack();
		try (var pack = RealPackTest.open(RealPackTest.saved(), true)) {
			var programs = pack.dimension("minecraft:overworld");
			var water = programs.program(ProgramId.DH_WATER).translate(DistantInputs.water(corners(false), true), AlphaTest.OFF);
			String fragment = water.sources.get(Stage.FRAGMENT);
			assertTrue(fragment.contains("reflection.rgb,damascium_strengthened( fresnelM, damascium_place)"));
			assertTrue(fragment.contains("iris_FragData0 = damascium_finished(iris_FragData0, damascium_place, damascium_isWater);"));
			assertTrue(fragment.contains("uniform float " + Haze.REACH));
			assertTrue(fragment.contains("lViewPos -(damascium_HazeStart < 0.0 ? 40.0: damascium_HazeStart)"));
			assertTrue(fragment.contains("uniform float " + Haze.START));
			assertTrue(vertex(water).contains("damascium_graded(iris_Extra.x == FAR_WATER ? farTint(iris_Color.rgb, damascium_texture)"));
			var plain = programs.program(ProgramId.DH_WATER).translate(DistantInputs.water(corners(false), false), AlphaTest.OFF);
			assertFalse(plain.sources.get(Stage.FRAGMENT).contains("damascium_finished"));
		}
	}

	private void checkDepth(Shader colored) throws Exception {
		var depth = colored.depthOnly();
		check(depth);
		assertEquals(vertex(colored), vertex(depth), "the corners land on the same bits");
		assertTrue(vertex(depth).contains("invariant gl_Position;"));
		check(colored.marking(1));
		var pixels = colored.ofMarks(1);
		assertNull(Glslang.check(folder, pixels));
		assertEquals(Set.of(), pixels.unsized);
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
