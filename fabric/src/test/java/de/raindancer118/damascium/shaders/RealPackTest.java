package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A big pack from the wild. Its licence does not allow a copy in here, so all of this is skipped unless it lies in run/lab/shaderpacks. */
public class RealPackTest {
	private static final Path PACK = Path.of("../run/lab/shaderpacks/ComplementaryReimagined_r5.9.3_Swell.zip");
	private static final List<String> DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

	@BeforeAll
	public static void needsThePack() {
		Assumptions.assumeTrue(Files.exists(PACK));
	}

	static Macros macros(boolean distantHorizons) {
		var macros = StandardMacros.of("1.21.1", "1.8.8", "LINUX", "4.6.0 NVIDIA 595.80", "4.60 NVIDIA", "NVIDIA Corporation",
				"NVIDIA GeForce RTX 4070/PCIe/SSE2", List.of("GL_ARB_shader_image_load_store"));
		macros.define("MC_MIPMAP_LEVEL", "4");
		if (distantHorizons) {
			macros.define("DISTANT_HORIZONS", "");
		}
		return macros;
	}

	/** More packs to check can stand in SHADER_PACKS, with ":" between them. */
	private static List<Path> packs() {
		String more = System.getenv("SHADER_PACKS");
		var packs = new ArrayList<>(List.of(PACK));
		if (more != null) {
			Stream.of(more.split(File.pathSeparator)).map(Path::of).forEach(packs::add);
		}
		return packs;
	}

	public static ShaderPack open(Map<String, String> saved, boolean distantHorizons) throws IOException {
		return open(PACK, saved, distantHorizons);
	}

	private static ShaderPack open(Path path, Map<String, String> saved, boolean distantHorizons) throws IOException {
		return ShaderPack.open(path, saved, macros(distantHorizons), EnumSet.allOf(Feature.class));
	}

	public static Map<String, String> saved() throws IOException {
		return ShaderPack.settings(Path.of(PACK + ".txt"));
	}

	/** Like the engine reads its own vertices: out of a buffer, with values per object that the fragment shader needs too. */
	static Inputs pulled() {
		return new Inputs(460, """
				layout(std430, binding = 3) readonly buffer iris_Vertices { uvec4 iris_vertices[]; };
				uniform mat4 iris_ModelView; uniform mat4 iris_Projection;
				uvec4 iris_raw = iris_vertices[gl_VertexID];
				vec3 iris_unpack(uint bits) { return vec3(bits & 1023u, bits >> 10 & 1023u, bits >> 20 & 1023u) / 1023.0; }
				""")
				.vertex("gl_Vertex", "vec3", "iris_unpack(iris_raw.x)")
				.vertex("gl_Color", "vec4", "unpackUnorm4x8(iris_raw.y)")
				.vertex("gl_Normal", "vec3", "iris_unpack(iris_raw.z)")
				.vertex("gl_MultiTexCoord0", "vec2", "unpackUnorm2x16(iris_raw.w)")
				.vertex("gl_MultiTexCoord1", "ivec2", "ivec2(iris_raw.xy >> 8 & 255u)")
				.vertex("mc_Entity", "int", "int(iris_raw.w >> 16)")
				.vertex("mc_midTexCoord", "vec2", "unpackUnorm2x16(iris_raw.w)")
				.vertex("at_tangent", "vec4", "vec4(iris_unpack(iris_raw.z), 1)")
				.vertex("at_midBlock", "vec3", "iris_unpack(iris_raw.z)")
				.vertex("dhMaterialId", "int", "int(iris_raw.w & 15u)")
				.everywhere("gl_ModelViewMatrix", "mat4", "iris_ModelView")
				.everywhere("gl_ProjectionMatrix", "mat4", "iris_Projection")
				.pass("entityId", "int", "int(iris_raw.x)")
				.pass("blockEntityId", "int", "int(iris_raw.x)")
				.pass("currentRenderedItemId", "int", "int(iris_raw.x)")
				.pass("entityColor", "vec4", "unpackUnorm4x8(iris_raw.y)")
				.pass(AlphaTest.VERTEX_ALPHA, "float", "0.5");
	}

	/** Everything that a dimension draws, translated. */
	static Map<String, Shader> translate(Dimension world, Inputs game, boolean distantHorizons) {
		var shaders = new LinkedHashMap<String, Shader>();
		for (var id : ProgramId.values()) {
			if (world.own(id) != null && (distantHorizons || !id.file.startsWith("dh_"))) {
				shaders.put(id.file, world.own(id).translate(id == ProgramId.FINAL ? Inputs.screen() : game, AlphaTest.OFF));
			}
		}
		for (var pass : Pass.values()) {
			for (var step : world.steps(pass)) {
				step.computes().forEach(compute -> shaders.put(compute.name, compute.translate()));
				if (step.program() != null) {
					shaders.put(step.program().name, step.program().translate(Inputs.screen(), AlphaTest.OFF));
				}
			}
		}
		world.finalComputes.forEach(compute -> shaders.put(compute.name, compute.translate()));
		return shaders;
	}

	/** Terrain draws its depth first, so all of its programs need the second one. */
	@Test
	void terrainCanDrawItsDepthFirst(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		for (var settings : List.of(saved(), Map.<String, String>of())) {
			try (var pack = open(settings, false)) {
				for (var dimension : DIMENSIONS) {
					var world = pack.dimension(dimension);
					for (var id : List.of(ProgramId.TERRAIN_SOLID, ProgramId.TERRAIN_CUTOUT)) {
						var shader = world.program(id).translate(pulled().depthFirst(), new AlphaTest(">", 0.1F));
						var depth = shader.depthOnly();
						assertNull(Glslang.check(folder, shader));
						assertNull(Glslang.check(folder, depth));
						assertEquals(shader.sources.get(Stage.VERTEX), depth.sources.get(Stage.VERTEX));
						assertTrue(shader.sources.get(Stage.VERTEX).contains("#pragma STDGL invariant(all)"));
						assertTrue(shader.sources.get(Stage.VERTEX).contains("\ninvariant gl_Position;"));
						assertTrue(depth.sources.get(Stage.FRAGMENT).contains("discard"));
						assertFalse(depth.sources.get(Stage.FRAGMENT).contains("layout(location"));
					}
				}
			}
		}
	}

	/** Constants meet other rules than uniforms, for example where something is divided by them. */
	@Test
	void constantsAreValidToo(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var failures = new ArrayList<String>();
		int count = 0;
		for (float number : new float[] {0, 1}) {
			var constants = new HashMap<String, Float>();
			for (var name : List.of("isEyeInWater", "rainStrength", "wetness", "blindness", "darknessFactor", "nightVision", "viewWidth",
					"viewHeight", "far", "near", "hideGUI")) {
				constants.put(name, number);
			}
			try (var pack = open(saved(), false)) {
				for (var dimension : DIMENSIONS) {
					for (var entry : translate(pack.dimension(dimension), pulled(), false).entrySet()) {
						var constant = entry.getValue().withConstants(constants);
						if (constant != null) {
							count++;
							String error = Glslang.check(folder, constant);
							if (error != null) {
								failures.add(dimension + " " + entry.getKey() + ": " + error);
							}
						}
					}
				}
			}
		}
		assertEquals(List.of(), failures);
		assertTrue(count > 50, count + " programs");
	}

	/** While somebody moves sliders, their numbers are uniforms. Here all of them at once. */
	@Test
	void slidersAreValidAsUniforms(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var failures = new ArrayList<String>();
		for (var path : packs()) {
			Set<String> options;
			try (var pack = open(path, Map.of(), false)) {
				options = pack.menu().screens.values().stream().flatMap(screen -> screen.entries().stream())
						.filter(entry -> entry.kind() == Menu.Kind.OPTION).map(Menu.Entry::name).collect(Collectors.toSet());
			}
			try (var pack = ShaderPack.open(path, Map.of(), macros(false), EnumSet.allOf(Feature.class), options, false)) {
				for (var dimension : DIMENSIONS) {
					for (var entry : translate(pack.dimension(dimension), pulled(), false).entrySet()) {
						String error = Glslang.check(folder, entry.getValue());
						if (error != null) {
							failures.add(path.getFileName() + " " + dimension + " " + entry.getKey() + ": " + error);
						}
					}
				}
				System.out.println(path.getFileName() + ": " + pack.live().names().size() + " of " + options.size() + " options are live");
			}
		}
		assertEquals(List.of(), failures);
	}

	@Test
	void otherPacksAreValidToo(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH) && packs().size() > 1);
		var failures = new ArrayList<String>();
		for (var path : packs().subList(1, packs().size())) {
			var checked = new HashSet<Map<Stage, String>>();
			int broken = failures.size();
			try (var pack = open(path, Map.of(), false)) {
				for (var dimension : DIMENSIONS) {
					for (var entry : translate(pack.dimension(dimension), pulled(), false).entrySet()) {
						String error = checked.add(entry.getValue().sources) ? Glslang.check(folder, entry.getValue()) : null;
						if (error != null) {
							failures.add(path.getFileName() + " " + dimension + " " + entry.getKey() + ": " + error);
						}
					}
				}
				System.out.println(path.getFileName() + ": " + checked.size() + " programs, " + (failures.size() - broken)
						+ " broken, warnings " + pack.warnings());
			} catch (RuntimeException | StackOverflowError wrong) {
				var trace = Stream.of(wrong.getStackTrace()).limit(6).toList();
				failures.add(path.getFileName() + ": " + wrong + " " + trace);
			}
		}
		failures.forEach(System.out::println);
		assertEquals(0, failures.size());
	}

	/** Options switch large parts of the code on and off, and nobody tries them all. */
	@Test
	void randomOptionsAreValid(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var random = new Random(1);
		var failures = new ArrayList<String>();
		for (int i = 0; i < 4; i++) {
			var saved = new HashMap<String, String>();
			boolean distantHorizons = i % 2 == 0;
			String dimension = DIMENSIONS.get(i % 3);
			try (var pack = open(Map.of(), distantHorizons)) {
				pack.menu().screens.values().stream().flatMap(screen -> screen.entries().stream())
						.filter(entry -> entry.kind() == Menu.Kind.OPTION)
						.map(entry -> pack.options().get(entry.name())).sorted(Comparator.comparing(Option::name))
						.filter(option -> random.nextInt(3) == 0)
						.forEach(option -> saved.put(option.name(), option.values().get(random.nextInt(option.values().size()))));
			}
			try (var pack = open(saved, distantHorizons)) {
				for (var entry : translate(pack.dimension(dimension), pulled(), distantHorizons).entrySet()) {
					String error = Glslang.check(folder, entry.getValue());
					if (error != null) {
						failures.add(dimension + " " + entry.getKey() + ": " + error + "\n" + saved);
					}
				}
			}
		}
		assertEquals(List.of(), failures);
	}

	@Test
	void everyProgramIsValidInEveryDimension(@TempDir Path folder) throws Exception {
		Assumptions.assumeTrue(Files.isExecutable(Glslang.PATH));
		var failures = new ArrayList<String>();
		// Many programs are the same in several dimensions
		var checked = new HashSet<Map<Stage, String>>();
		int count = 0;
		var more = new HashMap<>(saved());
		more.putAll(Map.of("COLORED_LIGHTING", "128", "SHADOW_QUALITY", "2"));
		var formats = List.of(Inputs.game(EnumSet.allOf(Inputs.Attribute.class)), Inputs.game(Set.of()), Inputs.lines(), pulled());
		for (var settings : List.of(saved(), Map.<String, String>of(), more)) {
			boolean distantHorizons = settings == more;
			try (var pack = open(settings, distantHorizons)) {
				for (var dimension : DIMENSIONS) {
					for (var format : formats) {
						for (var entry : translate(pack.dimension(dimension), format, distantHorizons).entrySet()) {
							count++;
							if (!checked.add(entry.getValue().sources)) {
								continue;
							}
							String error = Glslang.check(folder, entry.getValue());
							if (error != null) {
								failures.add(dimension + " " + entry.getKey() + ": " + error);
							}
						}
					}
				}
				assertEquals(List.of(), pack.warnings());
			}
		}
		System.out.println(count + " programs, " + checked.size() + " different, " + failures.size() + " broken");
		assertEquals(List.of(), failures.subList(0, Math.min(12, failures.size())));
		assertTrue(count > 0);
	}
}
