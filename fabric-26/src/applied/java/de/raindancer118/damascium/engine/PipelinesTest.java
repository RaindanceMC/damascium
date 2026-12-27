package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.GameFiles;
import de.raindancer118.damascium.vulkan.Software;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Everything the terrain is drawn with gets compiled while the game loads, and a resource pack that changes the shader is noticed. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PipelinesTest {
	private String minecrafts;
	private String pixels;

	boolean isOpenGl() {
		return false;
	}

	@BeforeAll
	void open() throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var device = isOpenGl() ? Software.openGl() : Software.open();
		Looks.load(true);
		new Canvas(device);
		minecrafts = file("terrain.vsh");
		pixels = file("terrain.fsh");
	}

	private static String file(String name) throws IOException {
		try (var file = GameFiles.open("assets/minecraft/shaders/core/" + name)) {
			return new String(file.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@AfterEach
	void restore() {
		Pipelines.look(source(minecrafts));
	}

	/** The shaders for far terrain and for the atmosphere are the same files for every version, and what they include is not. */
	@ParameterizedTest
	@ValueSource(ints = {0, 100})
	void theCardTakesAllOfIt(int atmosphere) {
		restore();
		var settings = Settings.get();
		int before = settings.horizon;
		settings.horizon = 64;
		settings.sunlight = settings.waterMirror = settings.plantSway = atmosphere;
		settings.heldLight = atmosphere / 50;
		try {
			var options = new OptionsRenderState();
			options.improvedTransparency = true;
			var ours = RenderPipelines.dynamicPipelinesToPrecompile(new ShaderManager.PipelineCompilationContext(options, true))
					.filter(key -> key.pipeline().getLocation().getNamespace().equals("damascium")).toList();
			var usual = isOpenGl() ? "_far_solid" : "_listed";
			for (var part : atmosphere > 0 ? List.of("_far_solid_air", "_air_mirror_lamps", "_air_sway_lamps")
					: List.of("_far_solid", usual)) {
				assertTrue(ours.stream().anyMatch(key -> key.pipeline().getLocation().getPath().endsWith(part)), part);
			}
			for (var key : ours) {
				assertNotNull(RenderSystem.getCompiledPipelineNullable(key.pipeline(), key.subpass()),
						key.pipeline().getLocation()::toString);
			}
		} finally {
			settings.horizon = before;
			settings.sunlight = settings.waterMirror = settings.plantSway = settings.heldLight = 0;
		}
	}

	/** Whatever is missing here would be compiled in the middle of the game. */
	@ParameterizedTest
	@CsvSource({"false,false", "false,true", "true,false", "true,true"})
	void allAreCompiledWhileLoading(boolean improvedFog, boolean improvedTransparency) {
		var options = new OptionsRenderState();
		options.improvedFog = improvedFog;
		options.improvedTransparency = improvedTransparency;
		var ours = RenderPipelines.dynamicPipelinesToPrecompile(new ShaderManager.PipelineCompilationContext(options, true))
				.filter(key -> key.pipeline().getLocation().getNamespace().equals("damascium")).collect(Collectors.toSet());
		for (var key : ours) {
			assertNotNull(RenderSystem.getCompiledPipelineNullable(key.pipeline(), key.subpass()), key.pipeline().getLocation()::toString);
		}
		var pipelines = ours.stream().map(PipelineCache.Key::pipeline).collect(Collectors.toSet());
		var needed = new HashSet<>();
		for (var layer : ChunkSectionLayer.values()) {
			for (var stage : improvedTransparency ? Pipelines.stages(layer) : Collections.<OitStage>singletonList(null)) {
				for (boolean mask : new boolean[] {false, true}) {
					for (var reading : isOpenGl() || Layer.of(layer) >= Layer.OPAQUE ? List.of(Pipelines.Reading.RUNS)
							: List.of(Pipelines.Reading.values())) {
						needed.add(
								Pipelines.of(layer, layer.pipeline(true, improvedFog, improvedTransparency, false, stage, mask), reading,
										0));
					}
				}
			}
		}
		assertEquals(needed, pipelines);
	}

	/** Nobody asks for these before the first leaf falls. */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void theCardTakesSwarms(boolean isCube) {
		var swarm = new SwarmPainter(isCube);
		for (var layer : List.of(SingleQuadParticle.Layer.OPAQUE_TERRAIN, SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN)) {
			compiles(swarm.like(layer.pipelineProvider().apply(null)), RenderPassLayouts.COLOR_DEPTH.subpass(0));
		}
		for (var stage : OitStage.values()) {
			compiles(swarm.like(SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN.pipelineProvider().apply(stage)), stage.subpass());
		}
	}

	private static void compiles(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
		assertNotNull(RenderSystem.getCompiledPipelineNullable(pipeline, subpass), pipeline.getLocation()::toString);
	}

	@Test
	void minecraftTakesOverFromAPackThatMovesCorners() {
		assertTrue(Pipelines.work());
		Pipelines.look(source(minecrafts + "\n"));
		assertFalse(Pipelines.work());
		Pipelines.look(source(minecrafts));
		assertTrue(Pipelines.work());
	}

	@Test
	void minecraftTakesOverFromABrokenPipeline() {
		assertFalse(Pipelines.gaveUp(Identifier.withDefaultNamespace("pipeline/solid_terrain")));
		assertTrue(Pipelines.work());
		assertTrue(Pipelines.gaveUp(Identifier.fromNamespaceAndPath("damascium", "pipeline/solid_terrain")));
		assertFalse(Pipelines.work());
	}

	private ShaderSource source(String terrain) {
		return new ShaderSource() {
			@Override
			public String getShader(Identifier id, ShaderType type) {
				return !id.equals(Identifier.withDefaultNamespace("core/terrain")) ? null : type == ShaderType.VERTEX ? terrain : pixels;
			}

			@Override
			public CachedIncludeSource getInclude(Identifier id) {
				return null;
			}

			@Override
			public void close() {}
		};
	}
}
