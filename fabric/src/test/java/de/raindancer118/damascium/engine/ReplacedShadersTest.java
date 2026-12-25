package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

class ReplacedShadersTest {
	private final Map<ResourceLocation, String> minecrafts = new HashMap<>();
	private final Map<ResourceLocation, String> now = new HashMap<>();

	private static String path(ResourceLocation file) {
		return "/assets/" + file.getNamespace() + "/" + file.getPath();
	}

	@BeforeEach
	void fill() {
		Stream.of(ReplacedShaders.TERRAIN, ReplacedShaders.RAIN).flatMap(List::stream)
				.forEach(file -> minecrafts.put(file, "text of\n" + file));
		now.putAll(minecrafts);
	}

	@AfterEach
	void leave() {
		assertFalse(look(minecrafts));
	}

	private static IoSupplier<InputStream> open(String text) {
		return text == null ? null : () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
	}

	private boolean look(Map<ResourceLocation, String> resources) {
		var pack = (PackResources) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {PackResources.class},
				(self, method, values) -> method.getName().equals("packId") ? "a pack" : null);
		ReplacedShaders.look(file -> Optional.ofNullable(open(resources.get(file))).map(text -> new Resource(pack, text)),
				file -> open(minecrafts.get(file)));
		return ReplacedShaders.terrain();
	}

	@Test
	void everyFileCounts() {
		for (var file : minecrafts.keySet()) {
			now.put(file, "something else");
			assertEquals(ReplacedShaders.TERRAIN.contains(file), look(now), file::toString);
			assertEquals(ReplacedShaders.RAIN.contains(file), ReplacedShaders.rain(), file::toString);
			now.put(file, minecrafts.get(file));
			assertFalse(look(now) || ReplacedShaders.rain(), file::toString);
		}
	}

	@Test
	void copiesDoNotCount() {
		now.replaceAll((file, text) -> text.replace("\n", "\r\n") + "\r\n");
		assertFalse(look(now));
	}

	/** Moonlight, which many mods need, shades entities like blocks unless somebody switches that off. */
	@Test
	void theLightOfEntitiesDoesNotCount() {
		var file = ResourceLocation.withDefaultNamespace("shaders/include/light.glsl");
		var entities = "#define POWER 0.6\nvec4 minecraft_mix_light(vec3 a, vec3 b, vec3 normal, vec4 color) { return color * POWER; }\n";
		var terrain = "vec4 minecraft_sample_lightmap(sampler2D map, ivec2 uv) {\n    return texture(map, clamp(uv / 256.0, 0.0, 1.0));\n}\n";
		minecrafts.put(file, entities + terrain);
		now.put(file, entities.replace("0.6", "0.5") + terrain.replace("    ", "\t"));
		assertFalse(look(now));
		now.put(file, entities + terrain.replace("256.0", "255.0"));
		assertTrue(look(now));
		now.put(file, "#define texture other\n" + entities + terrain);
		assertTrue(look(now));
		now.put(file, entities);
		assertTrue(look(now));
	}

	@Test
	void otherShadersDoNotCount() {
		now.put(ResourceLocation.withDefaultNamespace("shaders/core/rendertype_text.fsh"), "something else");
		assertFalse(look(now));
	}

	static boolean hasResources() {
		return Minecraft.class.getResource("/assets/minecraft/shaders/core/rendertype_solid.json") != null;
	}

	@Test
	@EnabledIf("hasResources")
	void theListsAreComplete() throws IOException {
		assertComplete(ReplacedShaders.TERRAIN);
		assertComplete(ReplacedShaders.RAIN);
	}

	/** Nothing it is drawn with is missing in the list. */
	private static void assertComplete(List<ResourceLocation> files) throws IOException {
		var used = new HashSet<ResourceLocation>();
		var includes = Pattern.compile("#moj_import\\s*<([^>]+)>");
		var programs = Pattern.compile("\"(vertex|fragment)\"\\s*:\\s*\"([^\"]+)\"");
		for (var file : files) {
			String text;
			try (var stream = Minecraft.class.getResourceAsStream(path(file))) {
				assertNotNull(stream, file::toString);
				text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
			}
			for (var match = includes.matcher(text); match.find();) {
				used.add(ResourceLocation.withDefaultNamespace("shaders/include/" + match.group(1)));
			}
			for (var match = programs.matcher(text); match.find();) {
				used.add(ResourceLocation
						.withDefaultNamespace("shaders/core/" + match.group(2) + (match.group(1).equals("vertex") ? ".vsh" : ".fsh")));
			}
			if (file.getPath().endsWith(".json")) {
				used.add(file);
			}
		}
		assertEquals(new HashSet<>(files), used);
	}
}
