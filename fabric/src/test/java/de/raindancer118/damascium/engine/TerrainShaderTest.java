package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.raindancer118.damascium.shaders.Glslang;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TerrainShaderTest {
	private static String text(String file, String... defines) {
		return "#version 430 core\n" + Texts.whole(file, defines);
	}

	@ParameterizedTest
	@ValueSource(strings = {"SINGLE,OPAQUE", "FLOWERS,ALPHA_TEST 0.5", "FLOWERS,ALPHA_TEST 0.1", "LISTED,SINGLE,OPAQUE", "LISTED,CHANGED,FLOWERS,ALPHA_TEST 0.5", "WATER",
		"WATER,HULLS", "TEXELS,FLOWERS,ALPHA_TEST 0.5", "TEXELS,LISTED,CHANGED,FLOWERS,ALPHA_TEST 0.1", "TEXELS,WATER,HULLS"})
	void everyVariantCompiles(String defines, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.exists(Glslang.PATH));
		var names = defines.split(",");
		assertNull(Glslang.check(folder, Map.of("vert", text("terrain.vsh", names), "frag", text("terrain.fsh", names))));
	}

	/** The card may only test and write the depth before the shader runs where nothing is thrown away. */
	@ParameterizedTest
	@ValueSource(strings = {"OPAQUE", "ALPHA_TEST 0.5", "WATER", "WATER,HULLS"})
	void testsTheDepthEarlyWhereNothingIsThrownAway(String defines, @TempDir Path folder) throws IOException, InterruptedException {
		assumeTrue(Files.exists(Glslang.PATH));
		var plain = Glslang.preprocess(folder, "frag", text("terrain.fsh", defines.split(",")));
		assertEquals(!plain.contains("discard"), plain.contains("early_fragment_tests"));
	}
}
