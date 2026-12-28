package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.platform.GameFiles;
import de.raindancer118.damascium.vulkan.Software;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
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
		new Passes(device, new Canvas(device));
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
			var ours = Pipelines.withOurs(List.of()).stream().filter(pipeline -> pipeline.getLocation().getNamespace().equals("damascium"))
					.toList();
			var usual = isOpenGl() ? "_far_solid" : "_listed";
			for (var part : atmosphere > 0 ? List.of("_far_solid_air", "_air_mirror_lamps", "_air_sway_lamps")
					: List.of("_far_solid", usual)) {
				assertTrue(ours.stream().anyMatch(pipeline -> pipeline.getLocation().getPath().endsWith(part)), part);
			}
			for (var pipeline : ours) {
				assertNotNull(RenderSystem.getCompiledPipelineNullable(pipeline), pipeline.getLocation()::toString);
			}
		} finally {
			settings.horizon = before;
			settings.sunlight = settings.waterMirror = settings.plantSway = settings.heldLight = 0;
		}
	}

	/** Whatever is missing here would be compiled in the middle of the game. */
	@Test
	void allAreCompiledWhileLoading() {
		Living.NONE.apply(Settings.get());
		var ours = RenderPipelines.optionalPipelines().stream()
				.filter(pipeline -> pipeline.getLocation().getNamespace().equals("damascium")).collect(Collectors.toSet());
		for (var pipeline : ours) {
			assertNotNull(RenderSystem.getCompiledPipelineNullable(pipeline), pipeline.getLocation()::toString);
		}
		var needed = new HashSet<>();
		for (var layer : ChunkSectionLayer.values()) {
			for (var reading : isOpenGl() || Layer.of(layer) >= Layer.OPAQUE ? List.of(Pipelines.Reading.RUNS)
					: List.of(Pipelines.Reading.values())) {
				needed.add(Pipelines.of(layer, layer.pipeline(true), reading, 0));
			}
			needed.add(Pipelines.of(layer, RenderPipelines.WIREFRAME_MULTIDRAW, Pipelines.Reading.RUNS, 0));
		}
		for (var stage : OitStage.values()) {
			needed.add(Pipelines.of(ChunkSectionLayer.TRANSLUCENT, RenderPipelines.OIT_TERRAIN_MULTIDRAW.getPipeline(stage),
					Pipelines.Reading.RUNS, 0));
			needed.add(RainPipelines.of(RenderPipelines.OIT_WEATHER.getPipeline(stage)));
		}
		needed.add(RainPipelines.of(RenderPipelines.WEATHER));
		assertEquals(needed, ours);
		assertEquals(needed.size(), ours.stream().map(RenderPipeline::getLocation).distinct().count(), "every one has its own name");
	}

	/** Otherwise the first leaf would wait for the driver. */
	@Test
	void swarmsAreCompiledWhileLoading() {
		try {
			var needed = new HashSet<RenderPipeline>();
			needed.add(SwarmPipelines.of(SingleQuadParticle.Layer.OPAQUE_TERRAIN.pipeline(), true));
			needed.add(SwarmPipelines.of(SingleQuadParticle.Layer.OPAQUE.pipeline(), true));
			needed.add(SwarmPipelines.of(SingleQuadParticle.Layer.OPAQUE.pipeline(), false));
			needed.add(SwarmPipelines.of(SingleQuadParticle.Layer.TRANSLUCENT.pipeline(), false));
			for (var stage : OitStage.values()) {
				needed.add(SwarmPipelines.of(SingleQuadParticle.Layer.TRANSLUCENT.oitPipelineSet().getPipeline(stage), false));
			}
			for (var name : List.of("fallingLeaves", "oreGlints")) {
				Living.only(name).apply(Settings.get());
				assertTrue(RenderPipelines.optionalPipelines().containsAll(needed), name);
			}
		} finally {
			Living.NONE.apply(Settings.get());
		}
	}

	/** All of them, whichever part of the living world is on. */
	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void theCardTakesSwarms(boolean isCube) {
		compiles(SwarmPipelines.of(SingleQuadParticle.Layer.OPAQUE.pipeline(), isCube));
		compiles(SwarmPipelines.of(SingleQuadParticle.Layer.TRANSLUCENT.pipeline(), isCube));
		for (var stage : OitStage.values()) {
			compiles(SwarmPipelines.of(SingleQuadParticle.Layer.TRANSLUCENT.oitPipelineSet().getPipeline(stage), isCube));
		}
	}

	private static void compiles(RenderPipeline pipeline) {
		assertNotNull(RenderSystem.getCompiledPipelineNullable(pipeline), pipeline.getLocation()::toString);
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

	/** That has nothing to do with the terrain. */
	@Test
	void onlyTheLivingWorldEndsWithItsPipelines() {
		assertTrue(SwarmPipelines.work());
		assertTrue(Pipelines.gaveUp(SwarmPipelines.of(SingleQuadParticle.Layer.OPAQUE.pipeline(), false).getLocation()));
		assertFalse(SwarmPipelines.work());
		assertTrue(Pipelines.work());
		restore();
		assertTrue(SwarmPipelines.work());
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
