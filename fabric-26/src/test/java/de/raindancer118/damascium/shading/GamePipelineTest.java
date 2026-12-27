package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.engine.PipelineCopy;
import de.raindancer118.damascium.shaders.AlphaTest;
import de.raindancer118.damascium.shaders.Glslang;
import de.raindancer118.damascium.shaders.Macros;
import de.raindancer118.damascium.shaders.ProgramId;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.Stage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Minecraft gives its shaders new names now and then. */
class GamePipelineTest {
	/** Terrain has programs of its own. Nothing else of this is drawn into the picture of a pack, or it stays as it is. */
	private static final Set<String> OTHERS = Set.of("animate_sprite", "debug_point", "panorama", "rendertype_end_portal",
			"rendertype_outline", "screenquad", "screentriangle", "sky_occluder", "terrain");

	@TempDir
	Path folder;

	@Test
	void packsKnowWhatTheWorldIsDrawnWith() {
		var unknown = PipelineCopy.all().map(GamePipeline::name).filter(name -> !Substitutes.KNOWN.contains(name) && !OTHERS.contains(name))
				.collect(Collectors.toCollection(TreeSet::new));
		assertEquals("", String.join(" ", unknown));
	}

	/** They have no vertices. A program that asks for those puts all clouds into one point. */
	@Test
	void cloudsAreFound() throws Exception {
		var clouds = PipelineCopy.all().map(GamePipeline::of).filter(GamePipeline::areClouds).findFirst().orElseThrow();
		var shaders = Files.createDirectories(folder.resolve("pack/shaders"));
		Files.writeString(shaders.resolve("gbuffers_clouds.vsh"),
				"#version 120\nvarying vec4 color;\nvoid main() { gl_Position = ftransform(); color = gl_Color; }\n");
		Files.writeString(shaders.resolve("gbuffers_clouds.fsh"),
				"#version 120\nvarying vec4 color;\nvoid main() { gl_FragData[0] = color; }\n");
		try (var pack = ShaderPack.open(folder.resolve("pack"), Map.of(), new Macros(Map.of("MC_VERSION", "12101")), Set.of())) {
			var shader = pack.dimension("minecraft:overworld").program(ProgramId.CLOUDS)
					.translate(Draws.inputs(clouds, false), AlphaTest.CUTOUT);
			var text = shader.sources.get(Stage.VERTEX);
			assertTrue(text.contains("iris_cloudPlace()") && text.contains("iris_cloudColor()"), text);
			if (Files.isExecutable(Glslang.PATH)) {
				assertNull(Glslang.check(folder, shader));
			}
		}
	}
}
