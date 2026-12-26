package de.raindancer118.damascium.shaders;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShaderPackTest {
	private static final String FRAGMENT = "#version 120\nvoid main() {}\n";

	@TempDir
	Path folder;

	private void write(String path, String text) throws IOException {
		var file = folder.resolve("shaders/" + path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}

	private ShaderPack open(Map<String, String> saved, Set<Feature> usable) throws IOException {
		return ShaderPack.open(folder, saved, new Macros(Map.of("MC_VERSION", "12101", "IS_IRIS", "")), usable);
	}

	private ShaderPack open(Map<String, String> saved) throws IOException {
		return open(saved, Set.of());
	}

	@Test
	void missingProgramsAreReplaced() throws IOException {
		write("gbuffers_textured.fsh", FRAGMENT);
		write("gbuffers_terrain.fsh", FRAGMENT);
		write("gbuffers_terrain.vsh", FRAGMENT);
		write("gbuffers_hand.vsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			var world = pack.dimension("minecraft:overworld");
			assertEquals("gbuffers_terrain", world.program(ProgramId.WATER).name);
			assertEquals("gbuffers_textured", world.program(ProgramId.HAND_WATER).name);
			assertNull(world.program(ProgramId.SHADOW_WATER));
			assertNull(world.program(ProgramId.SKY_BASIC));
			assertNull(world.own(ProgramId.WATER));
		}
	}

	/** Minecraft never draws terrain itself while there is a pack, so somebody has to. */
	@Test
	void packsWithoutProgramsForBlocksStillHaveTerrain() throws IOException {
		write("composite.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			var world = pack.dimension("minecraft:overworld");
			assertFalse(world.knowsTerrain());
			for (var id : List.of(ProgramId.TERRAIN_SOLID, ProgramId.TERRAIN_CUTOUT, ProgramId.WATER)) {
				assertNull(world.program(id), "chests and cracks stay with Minecraft");
				assertArrayEquals(new int[] {0}, world.terrain(id).drawBuffers);
				assertNull(world.terrain(id).blend);
			}
			assertEquals(Blend.OFF, world.terrain(ProgramId.SHADOW_WATER).blend);
			assertSame(world.terrain(ProgramId.TERRAIN_SOLID), world.terrain(ProgramId.WATER));
		}
		write("gbuffers_basic.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			var world = pack.dimension("minecraft:overworld");
			assertTrue(world.knowsTerrain());
			assertEquals("gbuffers_basic", world.terrain(ProgramId.WATER).name);
			assertEquals("shadow", world.terrain(ProgramId.SHADOW_CUTOUT).name);
		}
	}

	@Test
	void findsPassesInTheirOrder() throws IOException {
		for (var name : List.of("composite", "composite2", "composite10", "composite100", "deferred99")) {
			write(name + ".fsh", FRAGMENT);
		}
		write("composite2.csh", "const ivec3 workGroups = ivec3(4, 5, 6);\nvoid main() {}\n");
		write("composite2_a.csh", "const vec2 workGroupsRender = vec2(0.5, 0.25);\nvoid main() {}\n");
		write("composite2_c.csh", FRAGMENT);
		write("composite7.csh", FRAGMENT);
		write("setup1.csh", FRAGMENT);
		write("setup1.fsh", FRAGMENT);
		write("final_a.csh", FRAGMENT);
		try (var pack = open(Map.of())) {
			var world = pack.dimension("minecraft:overworld");
			assertEquals(List.of(0, 2, 7, 10), world.steps(Pass.COMPOSITE).stream().map(Dimension.Step::index).toList());
			var computes = world.steps(Pass.COMPOSITE).get(1).computes();
			assertEquals(List.of("composite2", "composite2_a"), computes.stream().map(compute -> compute.name).toList());
			assertArrayEquals(new int[] {4, 5, 6}, computes.get(0).groups);
			assertNull(computes.get(1).groups);
			assertArrayEquals(new float[] {0.5F, 0.25F}, computes.get(1).screen);
			assertNull(world.steps(Pass.COMPOSITE).get(2).program());
			assertEquals(1, world.steps(Pass.DEFERRED).size());
			assertNull(world.steps(Pass.SETUP).getFirst().program());
			assertEquals(1, world.finalComputes.size());
		}
	}

	@Test
	void dimensionsHaveTheirOwnFolders() throws IOException {
		write("composite.fsh", FRAGMENT);
		write("world0/composite1.fsh", FRAGMENT);
		write("world-1/composite2.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			assertEquals("/world0", pack.folder("minecraft:overworld"));
			assertEquals("/world-1", pack.folder("minecraft:the_nether"));
			assertEquals("/world0", pack.folder("minecraft:the_end"));
			assertEquals("composite2", pack.dimension("minecraft:the_nether").steps(Pass.COMPOSITE).getFirst().program().name);
		}
		write("dimension.properties",
				"#if MC_VERSION >= 12000\ndimension.deep/down=the_nether other:hell\n#endif\ndimension.nowhere=the_end\n");
		write("deep/down/composite3.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			assertEquals("/deep/down", pack.folder("other:hell"));
			assertEquals("/", pack.folder("minecraft:overworld"));
			assertEquals("/", pack.folder("minecraft:the_end"));
		}
	}

	/** One without programs for it takes it for terrain nearby, so whatever else it does with the distance would come on top. */
	@Test
	void onlyPacksThatKnowTheDistanceHearOfIt() throws IOException {
		write("world0/composite.fsh", FRAGMENT);
		try (var pack = openWithDistance(true)) {
			assertFalse(pack.knowsDistant());
			assertFalse(isTold(pack));
		}
		// Somebody else draws it
		try (var pack = openWithDistance(false)) {
			assertTrue(isTold(pack));
		}
		write("world1/dh_terrain.fsh", FRAGMENT);
		try (var pack = openWithDistance(true)) {
			assertTrue(pack.knowsDistant());
			assertTrue(isTold(pack));
		}
	}

	private ShaderPack openWithDistance(boolean isHidden) throws IOException {
		write("world0/composite1.fsh", "#version 120\nvoid main() {\n#ifdef DISTANT_HORIZONS\ngl_FragColor.r = 0.125;\n#endif\n}\n");
		return ShaderPack.open(folder, Map.of(), new Macros(Map.of(ShaderPack.DISTANT, "")), Set.of(), Set.of(), isHidden);
	}

	private static boolean isTold(ShaderPack pack) {
		var program = pack.dimension("minecraft:overworld").steps(Pass.COMPOSITE).getLast().program();
		return program.translate(Inputs.screen(), AlphaTest.OFF).sources.get(Stage.FRAGMENT).contains("0.125");
	}

	/** The renderer asks for the folder in every frame. */
	@Test
	void looksForTheProgramsOfADimensionOnlyOnce() throws IOException {
		write("world0/composite.fsh", FRAGMENT);
		write("world-1/composite.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			Files.delete(folder.resolve("shaders/world-1/composite.fsh"));
			assertEquals("/world-1", pack.folder("minecraft:the_nether"));
		}
	}

	@Test
	void optionsReachShadersAndProperties() throws IOException {
		write("lib/settings.glsl", "#define SIZE 1 // [1 2 3]\n//#define BLOOM\n");
		write("composite.fsh",
				"#include \"/lib/settings.glsl\"\n#ifdef BLOOM\n#endif\nconst int shadowMapResolution = SIZE;\nvoid main() {}\n");
		write("composite1.fsh", FRAGMENT);
		write("composite2.fsh", FRAGMENT);
		write("shaders.properties", """
				#if SIZE == 2
				clouds=off
				#endif
				#if IS_IRIS
				sun=false
				#endif
				program.composite1.enabled=BLOOM && !(SIZE || false)
				program.composite2.enabled=!BLOOM || false
				""");
		try (var pack = open(Map.of())) {
			assertNull(pack.properties().clouds());
			assertEquals(false, pack.properties().flag("sun", true));
			assertEquals(List.of("composite", "composite2"), names(pack));
			assertEquals(1, pack.dimension("a:b").directives.shadowResolution);
		}
		try (var pack = open(Map.of("SIZE", "2", "BLOOM", "true"))) {
			assertEquals("off", pack.properties().clouds());
			assertEquals(List.of("composite"), names(pack));
			assertEquals(2, pack.dimension("a:b").directives.shadowResolution);
		}
	}

	private static List<String> names(ShaderPack pack) {
		return pack.dimension("minecraft:overworld").steps(Pass.COMPOSITE).stream().map(step -> step.program().name).toList();
	}

	@Test
	void profilesTurnProgramsOff() throws IOException {
		write("composite.fsh", "#define SIZE 1 // [1 2 3]\n#define BLOOM\n#ifdef BLOOM\n#endif\n" + FRAGMENT);
		write("composite1.fsh", FRAGMENT);
		write("shaders.properties", """
				profile.LOW=SIZE=1
				profile.MIDDLE=profile.LOW !BLOOM !program.composite1
				profile.HIGH=SIZE:3 BLOOM
				screen=<profile> SIZE <empty> [MORE] NOTHING
				screen.MORE=*
				sliders=SIZE
				""");
		try (var pack = open(Map.of())) {
			assertEquals("LOW", pack.profiles().current(pack.options()).name());
			assertEquals(List.of("LOW", "MIDDLE", "HIGH"), pack.profiles().all().stream().map(Profiles.Profile::name).toList());
			var main = pack.menu().screens.get("");
			assertEquals(2, main.columns());
			assertEquals(List.of(new Menu.Entry(Menu.Kind.PROFILE, ""), new Menu.Entry(Menu.Kind.OPTION, "SIZE"), Menu.Entry.EMPTY,
					new Menu.Entry(Menu.Kind.SCREEN, "MORE"), Menu.Entry.EMPTY), main.entries());
			assertEquals(List.of(new Menu.Entry(Menu.Kind.OPTION, "BLOOM")), pack.menu().screens.get("MORE").entries());
			assertEquals(List.of("composite", "composite1"), names(pack));
		}
		try (var pack = open(Map.of("BLOOM", "false"))) {
			assertEquals("MIDDLE", pack.profiles().current(pack.options()).name());
			assertEquals(List.of("composite"), names(pack));
		}
		try (var pack = open(Map.of("SIZE", "2"))) {
			assertNull(pack.profiles().current(pack.options()));
		}
		write("shaders.properties", "profile.A=profile.B\nprofile.B=profile.A\n");
		assertThrows(PackException.class, () -> open(Map.of()));
	}

	@Test
	void featuresHaveToBePossible() throws IOException {
		write("composite.fsh", "#ifdef IRIS_FEATURE_SSBO\nconst int shadowMapResolution = 7;\n#endif\n" + FRAGMENT);
		write("shaders.properties", "iris.features.optional=SSBO SOMETHING\n#ifdef IRIS_FEATURE_SSBO\nbufferObject.1=16\n#endif\n");
		try (var pack = open(Map.of())) {
			assertEquals(1024, pack.dimension("a:b").directives.shadowResolution);
			assertTrue(pack.properties().storages.isEmpty());
		}
		try (var pack = open(Map.of(), Set.of(Feature.SSBO))) {
			assertEquals(7, pack.dimension("a:b").directives.shadowResolution);
			assertEquals(1, pack.properties().storages.size());
			assertEquals(Set.of(Feature.SSBO), pack.features());
		}
		write("shaders.properties", "iris.features.required=SSBO\n");
		assertThrows(PackException.class, () -> open(Map.of()));
		write("shaders.properties", "bufferObject.1=16\n");
		assertThrows(PackException.class, () -> open(Map.of(), Set.of(Feature.SSBO)));
	}

	@Test
	void aClosedPackStillKnowsItsMenu() throws IOException {
		write("composite.fsh", "#version 120\n#define BLOOM\n#ifdef BLOOM\n#endif\nvoid main() { gl_FragColor = vec4(1); }\n");
		var pack = open(Map.of());
		var world = pack.dimension("minecraft:overworld");
		pack.close();
		assertEquals("true", pack.options().value("BLOOM"));
		assertEquals(1, world.steps(Pass.COMPOSITE).getFirst().program().translate(Inputs.screen(), AlphaTest.OFF).outputs.size());
		assertThrows(IllegalStateException.class, () -> pack.dimension("minecraft:overworld"));
	}

	@Test
	void theHashKnowsPackAndOptions() throws IOException {
		write("composite.fsh", "#define SIZE 1 // [1 2 3]\n" + FRAGMENT);
		String first;
		try (var pack = open(Map.of()); var same = open(Map.of("SIZE", "1")); var other = open(Map.of("SIZE", "2"))) {
			first = pack.hash();
			assertEquals(first, same.hash());
			assertNotEquals(first, other.hash());
		}
		write("lib/a.txt", "x");
		try (var pack = open(Map.of())) {
			assertNotEquals(first, pack.hash());
		}
	}

	@Test
	void readsLanguagesAndTextureFilters() throws IOException {
		write("composite.fsh", FRAGMENT);
		write("lang/en_US.lang", "option.SIZE=Gr\u00F6\u00DFe\n");
		write("a.png", "");
		write("a.png.mcmeta", "{\"texture\": {\"blur\": true, \"clamp\" : false}}");
		write("c.png.mcmeta", "{\"texture\": {\"blur\": true, \"mipmap\": true}}");
		try (var pack = open(Map.of())) {
			assertEquals("Gr\u00F6\u00DFe", pack.language("en_us").get("option.SIZE"));
			assertTrue(pack.language("de_de").isEmpty());
			assertEquals(new ShaderPack.Filter(true, false, false), pack.filter(new TextureSource("/a.png", null)));
			assertEquals(new ShaderPack.Filter(false, false, false), pack.filter(new TextureSource("/b.png", null)));
			assertEquals(new ShaderPack.Filter(true, false, true), pack.filter(new TextureSource("/c.png", null)));
		}
	}

	@Test
	void missingIncludesAreNamed() throws IOException {
		write("composite.fsh", "\n#include \"lib/a.glsl\"\n" + FRAGMENT);
		try (var pack = open(Map.of())) {
			var error = assertThrows(PackException.class, () -> pack.dimension("a:b"));
			assertTrue(error.getMessage().contains("/lib/a.glsl"), error.getMessage());
			assertTrue(error.getMessage().contains("/composite.fsh:2"), error.getMessage());
		}
	}

	@Test
	void numbersOfBlocksItemsAndEntities() throws IOException {
		write("composite.fsh", FRAGMENT);
		write("block.properties", """
				block.5=stone minecraft:oak_door:half=upper:open=true \\
					%logs \\
				# not a block
					create:cogwheel
				#if MC_VERSION < 11300
				block.6=old
				#endif
				block.7=stone %forge:ores:lit=true
				layer.translucent=glass create:window
				""");
		write("item.properties", "item.1=stick a:b\nitem.2=stick\nitem.x=stone\n");
		write("entity.properties", "entity.3=cow\n");
		try (var pack = open(Map.of())) {
			var ids = pack.ids();
			assertEquals(List.of(
					new Ids.Rule(5, "minecraft:stone", false, Map.of()),
					new Ids.Rule(5, "minecraft:oak_door", false, Map.of("half", "upper", "open", "true")),
					new Ids.Rule(5, "create:cogwheel", false, Map.of()),
					new Ids.Rule(7, "minecraft:stone", false, Map.of()),
					new Ids.Rule(5, "minecraft:logs", true, Map.of()),
					new Ids.Rule(7, "forge:ores", true, Map.of("lit", "true"))), ids.blocks);
			assertEquals(Map.of("minecraft:stick", 2, "a:b", 1), ids.items);
			assertEquals(Map.of("minecraft:cow", 3), ids.entities);
			assertEquals(Map.of("minecraft:glass", "translucent", "create:window", "translucent"), ids.layers);
		}
	}

	@Test
	void aBackslashTooMuchDoesNotEatTheNextBlock() throws IOException {
		write("composite.fsh", FRAGMENT);
		write("block.properties", "block.1=stone dirt \\\n#comment\nblock.2=sand\n");
		try (var pack = open(Map.of())) {
			assertEquals(List.of("minecraft:stone", "minecraft:dirt", "minecraft:sand"),
					pack.ids().blocks.stream().map(Ids.Rule::name).toList());
		}
	}

	@Test
	void withoutBlockPropertiesTheOldNumbersCount() throws IOException {
		write("composite.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			assertTrue(pack.ids().blocks.contains(new Ids.Rule(9, "minecraft:water", false, Map.of())));
			assertTrue(pack.ids().blocks.contains(new Ids.Rule(35, "minecraft:light_blue_wool", false, Map.of())));
		}
	}

	@Test
	void aProgramWithoutVertexShaderGetsOne() throws IOException {
		write("composite.fsh", FRAGMENT);
		try (var pack = open(Map.of())) {
			var program = pack.dimension("a:b").steps(Pass.COMPOSITE).getFirst().program();
			assertNotNull(program.sources[Stage.VERTEX.ordinal()]);
			assertSame(PackProperties.Viewport.FULL, program.viewport);
		}
	}

	@Test
	void saysHowTheSurfacesAreMeant() {
		var macros = new Macros();
		StandardMacros.addSurfaces(macros, "lab-pbr/1.3");
		assertEquals(List.of("MC_TEXTURE_FORMAT_LAB_PBR", "MC_TEXTURE_FORMAT_LAB_PBR_1_3"),
				macros.list().lines().map(String::strip).toList());
	}

	@Test
	void versionsAsNumbers() {
		assertEquals("12101", StandardMacros.gameVersion("1.21.1"));
		assertEquals("12100", StandardMacros.gameVersion("1.21"));
		assertEquals("10809", StandardMacros.gameVersion("1.8.9-snapshot"));
		assertEquals("460", StandardMacros.glVersion("4.6.0 NVIDIA 595.80"));
		assertEquals("460", StandardMacros.glVersion("4.60 NVIDIA"));
		assertEquals("460", StandardMacros.glVersion("4.6 (Core Profile) Mesa 26.0"));
	}
}
