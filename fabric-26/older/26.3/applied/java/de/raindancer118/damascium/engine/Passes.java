package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Given;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.oit.OitRenderPassProvider;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.core.SectionPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryUtil;

/** In which passes {@link LevelRenderer} draws terrain, and what it binds there. */
final class Passes {
	private static final Vector4fc FARTHEST = new Vector4f(-Float.MAX_VALUE, 0, 0, 0);
	private static final Vector4fc NOTHING = new Vector4f(0);
	private final GpuDevice device;
	private final Canvas canvas;
	private final GpuTextureView bounds;
	private final GpuTextureView boundsInFront;
	private final GpuTextureView[] transmittance;
	private final GpuTextureView accumulated;
	/** Without it Minecraft asks the running game for the light. */
	private final Method layers;

	Passes(GpuDevice device, Canvas canvas) throws Exception {
		this.device = device;
		this.canvas = canvas;
		bounds = canvas.target(GpuFormat.RGBA32_FLOAT);
		boundsInFront = canvas.target(GpuFormat.RGBA32_FLOAT);
		transmittance = IntStream.range(0, LevelRenderer.OIT_TRANSMITTANCE_TARGET_COUNT)
				.mapToObj(i -> canvas.target(GpuFormat.RGBA16_FLOAT)).toArray(GpuTextureView[]::new);
		accumulated = canvas.target(GpuFormat.RGBA16_FLOAT);
		layers = Arrays.stream(ChunkSectionsToRender.class.getDeclaredMethods()).filter(method -> method.getName().equals("renderLayers"))
				.findFirst().orElseThrow();
		layers.setAccessible(true);
		var old = RenderSystem.setCurrentPipelineCache(new PipelineCache(device, shaders()));
		if (old != null) {
			old.close();
		}
	}

	/** @return Minecraft's */
	private static ShaderSource shaders() {
		try (var files = Given.files()) {
			var load = ShaderManager.class.getDeclaredMethod("loadConfigs", ResourceManager.class);
			load.setAccessible(true);
			return (ShaderSource) load.invoke(null, files);
		} catch (ReflectiveOperationException failure) {
			throw new AssertionError(failure);
		}
	}

	static void look(GlobalSettingsUniform globals, Vec3 camera) {
		globals.update(Canvas.SIZE, Canvas.SIZE, 0, 0, 0, 0, camera, false);
	}

	static void copy(GpuDevice device, GpuTexture from, GpuBuffer to) {
		device.createCommandEncoder().copyTextureToBuffer(from, to, 0, () -> {
		}, 0);
	}

	private void layers(RenderPass pass, ChunkSectionsToRender terrain, Canvas.Mode mode, ChunkSectionLayer... some) {
		RenderPipeline separate = mode.wireframe() ? RenderPipelines.WIREFRAME : null;
		RenderPipeline together = mode.wireframe() ? RenderPipelines.WIREFRAME_MULTIDRAW : null;
		try {
			layers.invoke(terrain, some, canvas.sampler, pass, mode.wireframe() ? canvas.withoutHoles : canvas.atlas, canvas.lightmap,
					separate, together);
		} catch (ReflectiveOperationException failure) {
			throw new AssertionError(failure);
		}
	}

	/** @param any ours is one of Minecraft's here */
	void draw(Object any, Canvas.Mode mode, boolean twice) {
		var terrain = (ChunkSectionsToRender) any;
		RenderSystem.resizeAllAutoStorageIndexBuffers();
		var encoder = device.createCommandEncoder();
		Optional<Vector4fc> background = Optional.of(new Vector4f(1, 0, 1, 1));
		var farthest = OptionalDouble.of(0);
		if (twice && terrain instanceof Terrain ours && ours.start(mode.wireframe())) {
			try (var pass = encoder.createRenderPass(() -> "First", canvas.color, background, canvas.depth, farthest)) {
				RenderSystem.bindDefaultUniforms(pass);
				layers(pass, terrain, mode, ChunkSectionLayer.SOLID, ChunkSectionLayer.CUTOUT);
			}
			ours.look(canvas.depth);
			background = Optional.empty();
			farthest = OptionalDouble.empty();
		}
		try (var pass = encoder.createRenderPass(() -> "Main", canvas.color, background, canvas.depth, farthest)) {
			RenderSystem.bindDefaultUniforms(pass);
			layers(pass, terrain, mode, ChunkSectionLayer.SOLID, ChunkSectionLayer.CUTOUT);
			if (!mode.oit()) {
				layers(pass, terrain, mode, ChunkSectionLayer.TRANSLUCENT);
			}
		}
		if (mode.oit()) {
			oit((stage, targets) -> terrain.renderOit(canvas.sampler, stage, targets, canvas.atlas, canvas.lightmap));
		}
	}

	void weather(boolean isOit, BiConsumer<RenderPass, OitStage> draws) {
		RenderSystem.resizeAllAutoStorageIndexBuffers();
		try (var pass = device.createCommandEncoder().createRenderPass(() -> "Weather", canvas.color,
				Optional.of(new Vector4f(0.4F, 0.5F, 0.3F, 1)), canvas.depth, OptionalDouble.of(0))) {
			RenderSystem.bindDefaultUniforms(pass);
			if (!isOit) {
				draws.accept(pass, null);
			}
		}
		if (isOit) {
			oit((stage, targets) -> {
				try (var pass = OitRenderPassProvider.createRenderPass(stage, () -> "Weather", targets)) {
					draws.accept(pass, stage);
				}
			});
		}
	}

	private void oit(BiConsumer<OitStage, OitRenderPassProvider.Parameters> draws) {
		var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		var encoder = device.createCommandEncoder();
		encoder.clearColorTexture(bounds.texture(), FARTHEST);
		for (var target : transmittance) {
			encoder.clearColorTexture(target.texture(), NOTHING);
		}
		encoder.clearColorTexture(accumulated.texture(), NOTHING);
		var targets = new OitRenderPassProvider.Parameters(bounds, transmittance, accumulated, canvas.depth);
		for (var stage : OitStage.values()) {
			draws.accept(stage, targets);
			if (stage == OitStage.DEPTH_BOUNDS) {
				try (var pass = pass("Cull", boundsInFront)) {
					pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.BLIT_DEPTH_BOUNDS));
					pass.setUniform("InSampler", bounds, nearest);
					pass.draw(3, 1, 0, 0);
					pass.setUniform("DepthBoundsSampler", bounds, nearest);
					pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_DEPTH_BOUNDS_CULL));
					pass.draw(3, 1, 0, 0);
				}
				targets.setDepthBoundsTargetView(boundsInFront);
			}
		}
		try (var pass = pass("Composite", canvas.color)) {
			pass.setUniform("Sampler0", accumulated, nearest);
			for (int i = 0; i < transmittance.length; i++) {
				pass.setUniform("Coeff" + i, transmittance[i], nearest);
			}
			pass.setUniform("DepthBoundsSampler", bounds, nearest);
			pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.OIT_COMPOSITE));
			pass.draw(3, 1, 0, 0);
		}
	}

	private RenderPass pass(String name, GpuTextureView target) {
		var pass = device.createCommandEncoder().createRenderPass(() -> name, target, Optional.empty(), canvas.depth,
				OptionalDouble.empty());
		RenderSystem.bindDefaultUniforms(pass);
		return pass;
	}

	static SectionCompiler compiler(boolean smooth, BlockModels models) {
		return new SectionCompiler(smooth, models.holes(), models.blocks(), models.fluids(), models.colors());
	}

	/**
	 * @param buffers closed by the scene.
	 * @return what Minecraft draws
	 */
	static ChunkSectionsToRender terrain(Scene scene, BlockModels models, List<GpuBuffer> buffers) {
		var draws = new EnumMap<ChunkSectionLayer, List<ChunkSectionsToRender.GpuMultiDrawIndexedIndirect>>(ChunkSectionLayer.class);
		var infos = new ArrayList<DynamicGpuData.ChunkSectionInfo>();
		int most = 0;
		for (var layer : ChunkSectionLayer.values()) {
			draws.put(layer, new ArrayList<>());
		}
		var place = scene.place;
		for (int i : scene.farFirst) {
			var from = scene.inSection(i);
			try (var pack = new SectionBufferBuilderPack()) {
				var results = compiler(true, models).compile(SectionPos.of(place.x, Place.LOWEST + i, place.z),
						place.copy(Place.LOWEST + i), VertexSorting.byDistance((float) from.x, (float) from.y, (float) from.z), pack);
				for (var part : results.renderedLayers.entrySet()) {
					var layer = part.getKey();
					var state = part.getValue().drawState();
					var vertices = buffer(buffers, GpuBuffer.USAGE_VERTEX, part.getValue().vertexBuffer());
					var order = part.getValue().indexBuffer();
					most = Math.max(most, order == null ? state.indexCount() : 0);
					infos.add(new DynamicGpuData.ChunkSectionInfo(place.x << 4, Place.LOWEST + i << 4, place.z << 4,
							Math.min(1F, (float) (Scene.NOW - scene.since[i]) / Scene.FADE)));
					var command = MemoryUtil.memAlloc(20).putInt(state.indexCount()).putInt(1).putInt(0).putInt(0).putInt(infos.size() - 1)
							.flip();
					draws.get(layer)
							.add(new ChunkSectionsToRender.GpuMultiDrawIndexedIndirect(vertices.slice(),
									order == null ? null : buffer(buffers, GpuBuffer.USAGE_INDEX, order).slice(),
									order == null ? null : state.indexType(),
									buffer(buffers, GpuBuffer.USAGE_INDIRECT_PARAMETERS, command).slice(), 1));
					MemoryUtil.memFree(command);
				}
				results.release();
			}
		}
		RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(most);
		return new ChunkSectionsToRender.DrawIndirect(
				RenderSystem.getDynamicUniforms().writeTerrainTransform(scene.view, Looks.ATLAS_WIDTH, Looks.atlasHeight), draws, most,
				RenderSystem.getDynamicUniforms().writeChunkSectionsInstanced(infos));
	}

	private static GpuBuffer buffer(List<GpuBuffer> buffers, int usage, ByteBuffer data) {
		var buffer = RenderSystem.getDevice().createBuffer(() -> "theirs", usage, data);
		buffers.add(buffer);
		return buffer;
	}
}
