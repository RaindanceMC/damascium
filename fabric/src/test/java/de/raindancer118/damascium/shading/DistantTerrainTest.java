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
import de.raindancer118.damascium.shaders.Macros;
import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.Pictures;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.RealPackTest;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.Stage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DistantTerrainTest {
	@TempDir
	Path folder;

	static String corners(boolean areListed) {
		return Sources.lines(FarTerrain.inputs(areListed, false));
	}

	private static String sharedCorners() {
		return Sources.lines(FarTerrain.sharedInputs());
	}

	/** Nothing comes from an attribute, the corners are in storage buffers. */
	@Test
	void aRealPackFindsTheCornersOfFarTerrain() throws Exception {
		RealPackTest.needsThePack();
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		try (var pack = RealPackTest.open(RealPackTest.saved(), true)) {
			for (var dimension : List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")) {
				var programs = pack.dimension(dimension);
				var opaque = programs.program(ProgramId.DH_TERRAIN).translate(DistantInputs.opaqueTerrain(corners(true)), AlphaTest.OFF);
				check(folder, opaque);
				checkDepth(folder, opaque);
				assertTrue(vertex(opaque).contains("damascium_list["));
				assertTrue(opaque.sources.get(Stage.FRAGMENT).contains("damascium_times(glColor, damascium_patterned("));
				var plants = DistantInputs.plants(Sources.lines(FarTerrain.inputs(true, true)), 0);
				var colored = programs.program(ProgramId.DH_TERRAIN).translate(plants, AlphaTest.OFF);
				check(folder, colored);
				checkDepth(folder, colored);
				assertTrue(colored.depthOnly().sources.get(Stage.FRAGMENT).contains("discard"), "a hole hides nothing");
				var water = programs.program(ProgramId.DH_WATER).translate(DistantInputs.water(corners(false), true, true), AlphaTest.OFF);
				check(folder, water);
				var shadow = programs.program(ProgramId.DH_SHADOW);
				if (shadow != null) {
					check(folder, shadow.translate(DistantInputs.shadow(corners(false)), AlphaTest.OFF));
				}
				assertFalse(vertex(water).contains("damascium_list"));
				assertFalse(vertex(water).contains("damascium_moved"), "nobody tests water, so it reports nothing");
			}
		}
	}

	/** A pack that only changes the finished picture. */
	@Test
	void aPackWithoutProgramsForBlocksGetsFarTerrainToo(@TempDir Path pack) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var shaders = Files.createDirectory(pack.resolve("shaders"));
		Files.writeString(shaders.resolve("composite.fsh"), "#version 120\nvoid main() {}\n");
		try (var opened = ShaderPack.open(pack, Map.of(), new Macros(Map.of()), Set.of())) {
			var programs = opened.dimension("minecraft:overworld");
			for (var layer : List.of(ProgramId.TERRAIN_SOLID, ProgramId.TERRAIN_CUTOUT)) {
				var inputs = DistantInputs.nearby(Sources.lines(FarTerrain.inputs(true, layer == ProgramId.TERRAIN_CUTOUT)),
						layer == ProgramId.TERRAIN_CUTOUT);
				var opaque = programs.terrain(layer).translate(inputs, AlphaTest.OFF);
				check(folder, opaque);
				checkDepth(folder, opaque, Set.of("gtexture", "lightmap"));
				assertFalse(Pipeline.doesMore(opaque));
			}
			check(folder, programs.terrain(ProgramId.WATER).translate(DistantInputs.waterNearby(sharedCorners(), true),
					AlphaTest.OFF));
			check(folder, programs.terrain(ProgramId.SHADOW_CUTOUT).translate(DistantInputs.shadowNearby(corners(false), false),
					AlphaTest.OFF));
		}
	}

	/** As if the pack had no others. */
	@Test
	void aRealPackDrawsItWithItsProgramsForBlocks() throws Exception {
		RealPackTest.needsThePack();
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		try (var pack = RealPackTest.open(RealPackTest.saved(), true)) {
			for (var dimension : List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end")) {
				var programs = pack.dimension(dimension);
				var opaque = programs.program(ProgramId.TERRAIN_SOLID)
						.translate(DistantInputs.nearby(corners(true), false), AlphaTest.OFF);
				check(folder, opaque);
				checkDepth(folder, opaque, Set.of("tex", "shadowtex0"));
				assertTrue(vertex(opaque).contains("= damascium_blockOfFace();"));
				assertFalse(Pipeline.doesMore(opaque), "only what the pack does itself counts");
				assertTrue(opaque.sources.get(Stage.FRAGMENT).contains("damascium_patterned("));
				assertTrue(opaque.ofMarks(0).sources.get(Stage.FRAGMENT).contains("= damascium_vdamascium_takeBlock("));
				var plants = DistantInputs.nearby(Sources.lines(FarTerrain.inputs(true, true)), true);
				var colored = programs.program(ProgramId.TERRAIN_CUTOUT).translate(plants, AlphaTest.OFF);
				check(folder, colored);
				checkDepth(folder, colored, Set.of("tex", "shadowtex0"));
				var water = programs.program(ProgramId.WATER).translate(DistantInputs.waterNearby(sharedCorners(), true),
						AlphaTest.OFF);
				check(folder, water);
				assertFalse(Pipeline.doesMore(water));
				for (var id : List.of(ProgramId.SHADOW_CUTOUT, ProgramId.SHADOW_WATER)) {
					boolean isWater = id == ProgramId.SHADOW_WATER;
					var shadow = programs.program(id);
					if (shadow != null) {
						check(folder, shadow.translate(DistantInputs.shadowNearby(corners(false), isWater), AlphaTest.OFF));
					}
				}
			}
		}
	}

	/** Says for each of them why it cannot be colored pixel by pixel, which is only slower. */
	@Test
	void otherPacksDrawItToo() throws Exception {
		var packs = RealPackTest.packs();
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH) && packs.size() > 1);
		for (var path : packs.subList(1, packs.size())) {
			try (var pack = RealPackTest.open(path, Map.of(), true)) {
				boolean isKnown = pack.knowsDistant();
				var programs = pack.dimension("minecraft:overworld");
				var solid = isKnown ? programs.program(ProgramId.DH_TERRAIN) : programs.terrain(ProgramId.TERRAIN_SOLID);
				var opaque = solid.translate(
						(isKnown ? DistantInputs.opaqueTerrain(corners(true)) : DistantInputs.nearby(corners(true), false))
								.changing(Pictures.changedBy(isKnown ? Pictures.FAR_DEPTH : Pictures.ANY_DEPTH, Stream.of(solid))),
						AlphaTest.OFF);
				check(folder, opaque);
				if (opaque.depthOnly() != null) {
					check(folder, opaque.depthOnly());
				}
				System.out.println(path.getParent().getFileName() + ": " + pixelByPixel(opaque));
				var liquid = isKnown ? programs.program(ProgramId.DH_WATER) : programs.terrain(ProgramId.WATER);
				if (liquid != null) {
					var inputs = isKnown ? DistantInputs.water(corners(false), true, liquid.standsInForTexture())
							: DistantInputs.waterNearby(sharedCorners(), true);
					check(folder, liquid.translate(inputs, AlphaTest.OFF));
				}
			}
		}
	}

	private String pixelByPixel(Shader opaque) throws Exception {
		Shader pixels;
		try {
			pixels = opaque.ofMarks(0);
		} catch (PackException tooMuch) {
			return "face by face, " + tooMuch.getMessage();
		}
		assertNull(Glslang.check(folder, pixels));
		return "pixel by pixel, leaves the size open of " + pixels.unsized;
	}

	/** The settings for haze and water do something with it. */
	@Test
	void aRealPackLetsThePlayerChangeItsLook() throws Exception {
		RealPackTest.needsThePack();
		try (var pack = RealPackTest.open(RealPackTest.saved(), true)) {
			var programs = pack.dimension("minecraft:overworld");
			var water = programs.program(ProgramId.DH_WATER).translate(DistantInputs.water(corners(false), true, true), AlphaTest.OFF);
			String fragment = water.sources.get(Stage.FRAGMENT);
			assertTrue(fragment.contains("reflection.rgb,damascium_strengthened( fresnelM, damascium_place)"));
			assertTrue(fragment.contains("iris_FragData0 = damascium_finished(iris_FragData0, damascium_place, damascium_isWater);"));
			assertTrue(fragment.contains("uniform float " + Haze.REACH));
			assertTrue(fragment.contains("lViewPos -(damascium_HazeStart < 0.0 ? 40.0: damascium_HazeStart)"));
			assertTrue(fragment.contains("uniform float " + Haze.START));
			assertTrue(vertex(water).contains("damascium_graded(iris_Extra.x == FAR_WATER ? farTint(iris_Color.rgb, damascium_texture)"));
			var plain = programs.program(ProgramId.DH_WATER).translate(DistantInputs.water(corners(false), false, false), AlphaTest.OFF);
			assertFalse(plain.sources.get(Stage.FRAGMENT).contains("damascium_finished"));
			assertFalse(vertex(plain).contains("farTint(iris_Color"));
			assertTrue(programs.program(ProgramId.DH_WATER).standsInForTexture());
			assertFalse(programs.program(ProgramId.WATER).standsInForTexture());
		}
	}

	static void checkDepth(Path folder, Shader colored) throws Exception {
		checkDepth(folder, colored, Set.of());
	}

	/** @param unsized the only textures of which the pack may leave the size to the graphics card */
	private static void checkDepth(Path folder, Shader colored, Set<String> unsized) throws Exception {
		var depth = colored.depthOnly();
		check(folder, depth);
		assertEquals(vertex(colored), vertex(depth), "the corners land on the same bits");
		assertTrue(vertex(depth).contains("invariant gl_Position;"));
		check(folder, colored.marking(1));
		var pixels = colored.ofMarks(1);
		assertNull(Glslang.check(folder, pixels));
		assertTrue(unsized.containsAll(pixels.unsized), () -> pixels.unsized.toString());
	}

	private static void check(Path folder, Shader shader) throws Exception {
		assertNull(Glslang.check(folder, shader));
		assertEquals(0, vertex(shader).lines().filter(line -> line.matches("\\s*in\\s.*")).count());
		assertTrue(shader.blocks.size() >= 3);
	}

	private static String vertex(Shader shader) {
		return shader.sources.get(Stage.VERTEX);
	}
}
