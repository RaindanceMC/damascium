package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Glslang;
import de.raindancer118.damascium.shaders.Inputs;
import de.raindancer118.damascium.shaders.Macros;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.Stage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourcesTest {
	/** Asks for everything that the terrain can tell a pack. */
	private static final String VERTEX = """
			#version 120
			attribute vec4 mc_Entity; attribute vec4 mc_midTexCoord; attribute vec4 at_tangent; attribute vec4 at_midBlock;
			varying vec4 all;
			void main() {
				gl_Position = ftransform();
				all = mc_Entity + mc_midTexCoord + at_tangent + at_midBlock + gl_Color + gl_MultiTexCoord0 + gl_MultiTexCoord1 + vec4(gl_Normal, 0.0);
			}
			""";
	private static final String FRAGMENT = "#version 120\nvarying vec4 all;\nvoid main() { gl_FragData[0] = all; }\n";
	private static final Pattern MACRO = Pattern.compile("\\bDAMASCIUM_\\w+");
	private static final Pattern INCLUDE = Pattern.compile("#include \"(.+)\"");

	@TempDir
	Path folder;

	@ParameterizedTest
	@ValueSource(strings = {"", "LISTED", "SHADOW", "TEXELS", "TEXELS LISTED", "TEXELS SHADOW"})
	void aPackGetsItsTerrain(String kind) throws Exception {
		var text = new StringBuilder();
		for (var word : kind.split(" ")) {
			text.append(word.isEmpty() ? "" : "#define DAMASCIUM_" + word + "\n");
		}
		text.append(read("pack.glsl"));
		for (var source : translate(Sources.terrain(text.toString()).depthFirst()).sources.values()) {
			assertEquals(0, MACRO.matcher(source).results().count(), source);
		}
	}

	/** @return the text with all others that it includes */
	private static String read(String file) {
		try (var stream = SourcesTest.class.getResourceAsStream("/assets/damascium/shaders/" + file)) {
			return INCLUDE.matcher(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
					.replaceAll(found -> Matcher.quoteReplacement(read(found.group(1))));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Without the engine the marks are in Minecraft's own vertices. */
	@Test
	void aPackGetsMinecraftsTerrain() throws Exception {
		var format = DefaultVertexFormat.BLOCK;
		var shader = translate(Sources.game(format.getElementAttributeNames(), format.getVertexSize() / 4, false, false));
		assertTrue(shader.sources.get(Stage.VERTEX).contains("iris_blockOf(iris_mark())"), shader.sources.get(Stage.VERTEX));
		var entity = DefaultVertexFormat.NEW_ENTITY;
		assertFalse(translate(Sources.game(entity.getElementAttributeNames(), entity.getVertexSize() / 4, false, false)).sources
				.get(Stage.VERTEX)
				.contains("iris_mark"));
	}

	/** Or the letters of a sign would be darker than what they stand on. */
	@Test
	void textAndItsBackgroundFaceTheSameWay() throws Exception {
		for (var format : List.of(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, DefaultVertexFormat.POSITION_COLOR_LIGHTMAP)) {
			var shader = translate(Sources.game(format.getElementAttributeNames(), format.getVertexSize() / 4, true, false));
			assertTrue(shader.sources.get(Stage.VERTEX).contains("iris_face()"), shader.sources.get(Stage.VERTEX));
		}
	}

	@Test
	void packsCanTellTextFromCreatures() throws Exception {
		var pack = VERTEX.replace("varying", "attribute float damascium_isText; varying").replace("gl_Normal",
				"gl_Normal * damascium_isText");
		var format = DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP;
		for (var text : List.of(true, false)) {
			var inputs = Sources.game(format.getElementAttributeNames(), format.getVertexSize() / 4, text, false);
			var source = translate(pack, inputs).sources.get(Stage.VERTEX);
			assertTrue(source.contains("float damascium_isText = " + (text ? "1.0;" : "0.0;")), source);
		}
	}

	private Shader translate(Inputs inputs) throws Exception {
		return translate(VERTEX, inputs);
	}

	private Shader translate(String vertex, Inputs inputs) throws Exception {
		var shaders = Files.createDirectories(folder.resolve("pack/shaders"));
		Files.writeString(shaders.resolve("gbuffers_terrain.vsh"), vertex);
		Files.writeString(shaders.resolve("gbuffers_terrain.fsh"), FRAGMENT);
		try (var pack = ShaderPack.open(folder.resolve("pack"), Map.of(), new Macros(Map.of("MC_VERSION", "12101")), Set.of())) {
			var shader = pack.dimension("minecraft:overworld").program(ProgramId.TERRAIN_SOLID).translate(inputs, AlphaTest.OFF);
			if (Files.isExecutable(Glslang.PATH)) {
				assertNull(Glslang.check(folder, shader));
			}
			return shader;
		}
	}

	@Test
	void followsConditions() {
		assertEquals("b\nd\n",
				Sources.lines("#define ONE\n#ifndef ONE\na\n#else\nb\n#endif\n#ifdef TWO\nc\n#endif\nd // e\n").replaceAll(" +", ""));
	}

	/** Dropping it without a word is what broke every pack once. */
	@Test
	void refusesWhatItCannotDo() {
		assertThrows(IllegalArgumentException.class, () -> Sources.lines("#define CORNER(i) corners[i]\n"));
		assertThrows(IllegalArgumentException.class, () -> Sources.lines("#define SIZE 4\n"));
		assertThrows(IllegalArgumentException.class, () -> Sources.lines("#if SIZE > 3\n#endif\n"));
		assertTrue(Sources.lines("#ifdef NOT\n#define SIZE 4\n#endif\n").isEmpty());
	}
}
